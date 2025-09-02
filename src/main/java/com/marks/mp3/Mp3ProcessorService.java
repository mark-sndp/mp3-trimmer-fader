package com.marks.mp3;

import org.apache.commons.io.FilenameUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Service
public class Mp3ProcessorService {

	private static final Logger logger = LoggerFactory.getLogger(Mp3ProcessorService.class);
	private static final String MP3_EXTENSION = "mp3";
	private static final int FADE_DURATION_SECONDS = 5;
	private static final String TRIMMED_SUFFIX = "_trimmed";
	private static final String TEMP_DIR_NAME = "temp";

	/**
	 * Processes all MP3 files in the input directory: renames, trims, fades, and
	 * outputs them. Uses a temp directory in the root where the jar is run for
	 * intermediate files.
	 * 
	 * @param inputDir  Path to input directory containing MP3 files
	 * @param outputDir Path to output directory for processed files
	 */
	public void processDirectory(String inputDir, String outputDir) throws IOException, InterruptedException {
		Path inputPath = Paths.get(inputDir);
		Path outputPath = Paths.get(outputDir);

		// Create output directory if it doesn't exist
		Files.createDirectories(outputPath);

		// Create temporary directory for faded files in the root directory where the
		// jar is run
		Path tempPath = Paths.get(System.getProperty("user.dir"), TEMP_DIR_NAME);
		Files.createDirectories(tempPath);

		// Get all MP3 files from input directory
		List<File> mp3Files = getMp3Files(inputPath.toFile());

		if (mp3Files.isEmpty()) {
			logger.info("No MP3 files found in input directory: {}", inputDir);
			return;
		}

		logger.info("Found {} MP3 files to process", mp3Files.size());

		// Step 1: Rename all files (replace spaces with underscores)
		logger.info("Starting rename processing for all files...");
		List<File> renamedFiles = new ArrayList<>();
		for (File mp3File : mp3Files) {
			try {
				File renamedFile = applyRenaming(mp3File, tempPath);
				if (renamedFile != null) {
					renamedFiles.add(renamedFile);
				}
			} catch (Exception e) {
				logger.error("Error renaming file {}: {}", mp3File.getName(), e.getMessage(), e);
			}
		}

		logger.info("Rename processing completed. {} files successfully renamed", renamedFiles.size());

		// Step 2: Apply trimming to all renamed files
		logger.info("Starting trim processing for all renamed files...");
		List<File> trimmedFiles = new ArrayList<>();
		for (File renamedFile : renamedFiles) {
			try {
				File trimmedFile = applyTrimming(renamedFile, tempPath);
				if (trimmedFile != null) {
					trimmedFiles.add(trimmedFile);
				}
			} catch (Exception e) {
				logger.error("Error trimming file {}: {}", renamedFile.getName(), e.getMessage(), e);
			}
		}

		logger.info("Trim processing completed. {} files successfully trimmed", trimmedFiles.size());

		// Step 3: Apply fading to all trimmed files (final step)
		logger.info("Starting fade processing for all trimmed files...");
		for (File trimmedFile : trimmedFiles) {
			try {
				applyFading(trimmedFile, outputPath);
			} catch (Exception e) {
				logger.error("Error applying fade to file {}: {}", trimmedFile.getName(), e.getMessage(), e);
			}
		}

		logger.info("Fade processing completed");

		// Force garbage collection to release any file handles
		System.gc();

		// Clean up temporary directory
		cleanupTempDirectory(tempPath);
		logger.info("MP3 processing completed successfully!");
		logger.info("Processing order: Rename -> Trim -> Fade");

		// Delete temp directory
		try {
			Files.deleteIfExists(tempPath);
			logger.info("Temporary directory '{}' deleted successfully.", tempPath);
		} catch (IOException e) {
			logger.warn("Could not delete temporary directory '{}': {}", tempPath, e.getMessage());
		}

		// Final check for temp directory cleanup
		if (Files.exists(tempPath)) {
			logger.warn("Note: Temporary directory '{}' could not be fully cleaned up due to file locking.", tempPath);
			// Delete temp folder after JVM exit
			tempPath.toFile().deleteOnExit();
			logger.warn("You may need to manually delete this directory later.");
		}
	}

	/**
	 * Renames the input MP3 file by replacing spaces with underscores and copies it
	 * to the temp directory.
	 * 
	 * @param inputFile The original MP3 file
	 * @param tempDir   The temp directory for renamed files
	 * @return The renamed file in the temp directory
	 * @throws IOException if file operations fail
	 */
	private File applyRenaming(File inputFile, Path tempDir) throws IOException {
		String originalName = inputFile.getName();
		String baseName = FilenameUtils.getBaseName(originalName);

		// Replace spaces with underscores
		String renamedBaseName = baseName.replace(" ", "_");
		String renamedFileName = renamedBaseName + "." + MP3_EXTENSION;

		logger.info("Renaming: {} -> {}", originalName, renamedFileName);

		File renamedFile = tempDir.resolve(renamedFileName).toFile();

		// Copy the file to the temp directory with the new name
		try {
			Files.copy(inputFile.toPath(), renamedFile.toPath());
			logger.info("Successfully renamed: {}", renamedFileName);
			return renamedFile;
		} catch (IOException e) {
			logger.error("Failed to rename file {}: {}", originalName, e.getMessage());
			throw e;
		}
	}

	/**
	 * Applies a fade-in and fade-out effect to the trimmed MP3 file and writes the
	 * result to the output directory.
	 * 
	 * @param trimmedFile The trimmed MP3 file
	 * @param outputDir   The output directory for the faded file
	 * @throws IOException          if file operations fail
	 * @throws InterruptedException if the process is interrupted
	 */
	private void applyFading(File trimmedFile, Path outputDir) throws IOException, InterruptedException {
		String trimmedFileName = trimmedFile.getName();
		String baseName = FilenameUtils.getBaseName(trimmedFileName);

		// Remove the trimmed suffix and get the final output name
		String finalBaseName = baseName.replace(TRIMMED_SUFFIX, "");
		String finalFileName = finalBaseName + "." + MP3_EXTENSION;

		logger.info("Applying fade to: {} -> {}", trimmedFileName, finalFileName);

		// Get duration for fade-out calculation
		double duration = getAudioDuration(trimmedFile);
		if (duration <= 0) {
			logger.error("Could not determine duration for trimmed file: {}", trimmedFileName);
			return;
		}

		// Get bitrate for preservation
		String bitrate = getAudioBitrate(trimmedFile);
		if (bitrate == null) {
			logger.warn("Could not determine bitrate for file: {}, using default", trimmedFileName);
			bitrate = "128"; // Default bitrate
		}

		File finalFile = outputDir.resolve(finalFileName).toFile();

		List<String> command = buildFadeCommand(trimmedFile, finalFile, duration, bitrate);

		logger.debug("Executing fade command: {}", String.join(" ", command));

		boolean success = executeFFmpegCommand(command, trimmedFileName, "fade");

		if (success) {
			logger.info("Successfully applied fade to: {}", finalFileName);
		}
	}

	/**
	 * Trims the input MP3 file to half its duration and writes the result to the
	 * temp directory.
	 * 
	 * @param inputFile The renamed MP3 file
	 * @param tempDir   The temp directory for trimmed files
	 * @return The trimmed file in the temp directory, or null if trimming failed
	 * @throws IOException          if file operations fail
	 * @throws InterruptedException if the process is interrupted
	 */
	private File applyTrimming(File inputFile, Path tempDir) throws IOException, InterruptedException {
		String inputFileName = inputFile.getName();
		String baseName = FilenameUtils.getBaseName(inputFileName);

		// Create trimmed filename (input should already be renamed)
		String trimmedFileName = baseName + TRIMMED_SUFFIX + "." + MP3_EXTENSION;

		logger.info("Applying trim to: {} -> {}", inputFileName, trimmedFileName);

		// Get duration for trimming calculation using integer seconds like the bash
		// script
		int durationSeconds = getAudioDurationInSeconds(inputFile);
		if (durationSeconds <= 0) {
			logger.error("Could not determine duration for file: {}", inputFileName);
			return null;
		}

		// Calculate half duration in seconds (like the bash script)
		int halfDurationSeconds = durationSeconds / 2;
		logger.info("File duration: {}s, trimming to: {}s", durationSeconds, halfDurationSeconds);

		File trimmedFile = tempDir.resolve(trimmedFileName).toFile();

		List<String> command = buildTrimCommand(inputFile, trimmedFile, halfDurationSeconds);

		logger.debug("Executing trim command: {}", String.join(" ", command));

		boolean success = executeFFmpegCommand(command, inputFileName, "trim");

		if (success) {
			logger.info("Successfully trimmed: {}", trimmedFileName);
			return trimmedFile;
		} else {
			return null;
		}
	}

	/**
	 * Recursively deletes the temp directory and its contents, retrying up to 5
	 * times per file/folder if needed.
	 * 
	 * @param tempPath Path to the temp directory
	 */
	private void cleanupTempDirectory(Path tempPath) {
		// Try to delete the temp directory and all its contents recursively, with
		// retries
		try {
			if (Files.exists(tempPath)) {
				Files.walk(tempPath).sorted((a, b) -> b.compareTo(a)) // delete children before parents
						.forEach(path -> deleteWithRetry(path, 5));
			}
		} catch (IOException e) {
			logger.warn("Error deleting temp directory: {}", e.getMessage());
		}
	}

	/**
	 * Attempts to delete the given file or directory, retrying up to maxRetries
	 * times with a 1 second delay if needed.
	 * 
	 * @param path       Path to file or directory to delete
	 * @param maxRetries Maximum number of attempts
	 */
	private void deleteWithRetry(Path path, int maxRetries) {
		for (int attempt = 1; attempt <= maxRetries; attempt++) {
			try {
				Files.deleteIfExists(path);
				logger.debug("Successfully deleted: {}", path);
				return;
			} catch (IOException e) {
				if (attempt == maxRetries) {
					logger.warn("Failed to delete {} after {} attempts: {}", path, maxRetries, e.getMessage());
				} else {
					try {
						Thread.sleep(1000L); // Fixed 1 second delay between retries
					} catch (InterruptedException ie) {
						Thread.currentThread().interrupt();
						logger.warn("Delete retry was interrupted for: {}", path);
						return;
					}
				}
			}
		}
	}

	/**
	 * Builds the FFmpeg command to apply fade-in and fade-out effects to an MP3
	 * file.
	 * 
	 * @param inputFile  The input MP3 file
	 * @param outputFile The output MP3 file
	 * @param duration   Duration of the input file in seconds
	 * @param bitrate    Bitrate to use for output
	 * @return List of command arguments for FFmpeg
	 */
	private List<String> buildFadeCommand(File inputFile, File outputFile, double duration, String bitrate) {
		List<String> command = new ArrayList<>();
		command.add("ffmpeg");
		command.add("-i");
		command.add(inputFile.getAbsolutePath());

		// Calculate fade-out start time (duration minus fade duration) - keep as
		// decimal
		double fadeOutStart = Math.max(0.0, duration - FADE_DURATION_SECONDS);

		// Apply fade in and fade out filters based on the bash script logic
		String filters = String.format("afade=t=in:ss=0:d=%d,afade=t=out:st=%.2f:d=%d", FADE_DURATION_SECONDS,
				fadeOutStart, FADE_DURATION_SECONDS);

		logger.debug("Fade filters for {} (duration: {:.2f}s): {}", inputFile.getName(), duration, filters);

		command.add("-af");
		command.add(filters);

		// Preserve original codec and bitrate
		command.add("-c:a");
		command.add("libmp3lame");
		command.add("-b:a");
		command.add(bitrate + "k");
		command.add("-vn"); // No video
		command.add("-y"); // Overwrite output file if it exists
		command.add(outputFile.getAbsolutePath());

		return command;
	}

	/**
	 * Builds the FFmpeg command to trim an MP3 file to a specified duration.
	 * 
	 * @param inputFile           The input MP3 file
	 * @param outputFile          The output MP3 file
	 * @param trimDurationSeconds Duration to trim to, in seconds
	 * @return List of command arguments for FFmpeg
	 */
	private List<String> buildTrimCommand(File inputFile, File outputFile, int trimDurationSeconds) {
		List<String> command = new ArrayList<>();
		command.add("ffmpeg");
		command.add("-i");
		command.add(inputFile.getAbsolutePath());

		// Trim to specified duration (use integer seconds like the bash script)
		command.add("-t");
		command.add(String.valueOf(trimDurationSeconds));

		// Use codec copy to preserve quality and avoid re-encoding (like the bash
		// script)
		command.add("-acodec");
		command.add("copy");
		command.add("-y"); // Overwrite output file if it exists
		command.add(outputFile.getAbsolutePath());

		return command;
	}

	/**
	 * Executes an FFmpeg command and logs its output.
	 * 
	 * @param command   The FFmpeg command as a list of arguments
	 * @param fileName  The name of the file being processed
	 * @param operation The operation being performed (e.g., "trim", "fade")
	 * @return true if the command succeeded, false otherwise
	 * @throws IOException          if process execution fails
	 * @throws InterruptedException if the process is interrupted
	 */
	private boolean executeFFmpegCommand(List<String> command, String fileName, String operation)
			throws IOException, InterruptedException {
		ProcessBuilder processBuilder = new ProcessBuilder(command);
		processBuilder.redirectErrorStream(true);

		Process process = null;
		try {
			process = processBuilder.start();

			// Read output
			try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
				String line;
				while ((line = reader.readLine()) != null) {
					if (line.contains("error") || line.contains("Error") || line.contains("failed")) {
						logger.error("FFmpeg {}: {}", operation, line);
					} else if (line.trim().length() > 0) {
						// Show all non-empty FFmpeg output at INFO level for visibility
						logger.info("FFmpeg {}: {}", operation, line);
					}
				}
			}

			boolean finished = process.waitFor(60, TimeUnit.SECONDS);

			if (!finished) {
				process.destroyForcibly();
				process.waitFor(5, TimeUnit.SECONDS); // Wait for forced termination
				logger.error("FFmpeg {} process timed out for file: {}", operation, fileName);
				return false;
			}

			int exitCode = process.exitValue();
			if (exitCode != 0) {
				logger.error("FFmpeg {} failed with exit code {} for file: {}", operation, exitCode, fileName);
				return false;
			}

			// Give Windows time to release file handles
			Thread.sleep(500);
			return true;

		} finally {
			if (process != null && process.isAlive()) {
				process.destroyForcibly();
				process.waitFor(5, TimeUnit.SECONDS);
			}
		}
	}

	/**
	 * Uses ffprobe to get the duration (in seconds) of an audio file.
	 * 
	 * @param audioFile The audio file
	 * @return Duration in seconds (as double)
	 * @throws IOException          if process execution fails
	 * @throws InterruptedException if the process is interrupted
	 */
	private double getAudioDuration(File audioFile) throws IOException, InterruptedException {
		List<String> command = new ArrayList<>();
		command.add("ffprobe");
		command.add("-v");
		command.add("quiet");
		command.add("-show_entries");
		command.add("format=duration");
		command.add("-of");
		command.add("csv=p=0");
		command.add(audioFile.getAbsolutePath());

		ProcessBuilder processBuilder = new ProcessBuilder(command);
		processBuilder.redirectErrorStream(true);

		Process process = null;
		try {
			process = processBuilder.start();

			String output;
			try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
				output = reader.readLine();
			}

			boolean finished = process.waitFor(30, TimeUnit.SECONDS);

			if (!finished) {
				process.destroyForcibly();
				process.waitFor(5, TimeUnit.SECONDS);
				throw new RuntimeException("FFprobe process timed out for file: " + audioFile.getName());
			}

			if (process.exitValue() != 0 || output == null || output.trim().isEmpty()) {
				throw new RuntimeException("Failed to get duration for file: " + audioFile.getName());
			}

			try {
				double duration = Double.parseDouble(output.trim());
				logger.debug("Duration for {}: {:.2f}s", audioFile.getName(), duration);
				return duration;
			} catch (NumberFormatException e) {
				throw new RuntimeException(
						"Invalid duration format for file: " + audioFile.getName() + ", got: " + output);
			}
		} finally {
			if (process != null && process.isAlive()) {
				process.destroyForcibly();
				process.waitFor(5, TimeUnit.SECONDS);
			}
		}
	}

	/**
	 * Uses ffprobe to get the bitrate (in kbps) of an audio file.
	 * 
	 * @param audioFile The audio file
	 * @return Bitrate as a string (kbps), or null if not found
	 * @throws IOException          if process execution fails
	 * @throws InterruptedException if the process is interrupted
	 */
	private String getAudioBitrate(File audioFile) throws IOException, InterruptedException {
		List<String> command = new ArrayList<>();
		command.add("ffprobe");
		command.add("-v");
		command.add("quiet");
		command.add("-show_entries");
		command.add("format=bit_rate");
		command.add("-of");
		command.add("csv=p=0");
		command.add(audioFile.getAbsolutePath());

		ProcessBuilder processBuilder = new ProcessBuilder(command);
		processBuilder.redirectErrorStream(true);

		Process process = null;
		try {
			process = processBuilder.start();

			String output;
			try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
				output = reader.readLine();
			}

			boolean finished = process.waitFor(30, TimeUnit.SECONDS);

			if (!finished) {
				process.destroyForcibly();
				process.waitFor(5, TimeUnit.SECONDS);
				logger.warn("FFprobe process timed out while getting bitrate for file: {}", audioFile.getName());
				return null;
			}

			if (process.exitValue() != 0 || output == null || output.trim().isEmpty()) {
				logger.warn("Failed to get bitrate for file: {}", audioFile.getName());
				return null;
			}

			try {
				// Convert bits per second to kilobits per second
				long bitrateInBps = Long.parseLong(output.trim());
				int bitrateInKbps = (int) (bitrateInBps / 1000);
				logger.debug("Bitrate for {}: {}k", audioFile.getName(), bitrateInKbps);
				return String.valueOf(bitrateInKbps);
			} catch (NumberFormatException e) {
				logger.warn("Invalid bitrate format for file: {}, got: {}", audioFile.getName(), output);
				return null;
			}
		} finally {
			if (process != null && process.isAlive()) {
				process.destroyForcibly();
				process.waitFor(5, TimeUnit.SECONDS);
			}
		}
	}

	/**
	 * Uses ffprobe to get the duration (in integer seconds) of an audio file.
	 * 
	 * @param audioFile The audio file
	 * @return Duration in seconds (as int)
	 * @throws IOException          if process execution fails
	 * @throws InterruptedException if the process is interrupted
	 */
	private int getAudioDurationInSeconds(File audioFile) throws IOException, InterruptedException {
		List<String> command = new ArrayList<>();
		command.add("ffprobe");
		command.add("-v");
		command.add("quiet");
		command.add("-show_entries");
		command.add("format=duration");
		command.add("-of");
		command.add("csv=p=0");
		command.add(audioFile.getAbsolutePath());

		ProcessBuilder processBuilder = new ProcessBuilder(command);
		processBuilder.redirectErrorStream(true);

		Process process = null;
		try {
			process = processBuilder.start();

			String output;
			try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
				output = reader.readLine();
			}

			boolean finished = process.waitFor(30, TimeUnit.SECONDS);

			if (!finished) {
				process.destroyForcibly();
				process.waitFor(5, TimeUnit.SECONDS);
				throw new RuntimeException("FFprobe process timed out for file: " + audioFile.getName());
			}

			if (process.exitValue() != 0 || output == null || output.trim().isEmpty()) {
				throw new RuntimeException("Failed to get duration for file: " + audioFile.getName());
			}

			try {
				// Parse duration and convert to integer seconds (like the bash script)
				double durationDouble = Double.parseDouble(output.trim());
				int durationSeconds = (int) durationDouble; // Remove fractions like the bash script
				logger.debug("Duration for {}: {}s", audioFile.getName(), durationSeconds);
				return durationSeconds;
			} catch (NumberFormatException e) {
				throw new RuntimeException(
						"Invalid duration format for file: " + audioFile.getName() + ", got: " + output);
			}
		} finally {
			if (process != null && process.isAlive()) {
				process.destroyForcibly();
				process.waitFor(5, TimeUnit.SECONDS);
			}
		}
	}

	/**
	 * Returns a list of all MP3 files in the given directory.
	 * 
	 * @param directory The directory to search
	 * @return List of MP3 files
	 */
	private List<File> getMp3Files(File directory) {
		List<File> mp3Files = new ArrayList<>();

		if (!directory.exists() || !directory.isDirectory()) {
			logger.error("Input directory does not exist or is not a directory: {}", directory.getAbsolutePath());
			return mp3Files;
		}

		File[] files = directory.listFiles();
		if (files != null) {
			for (File file : files) {
				if (file.isFile() && MP3_EXTENSION.equalsIgnoreCase(FilenameUtils.getExtension(file.getName()))) {
					mp3Files.add(file);
				}
			}
		}

		return mp3Files;
	}
}
