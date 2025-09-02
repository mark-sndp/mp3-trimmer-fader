package com.marks.mp3;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.stereotype.Component;

@SpringBootApplication
public class Mp3TrimmerFaderApplication {

	public static void main(String[] args) {
		SpringApplication.run(Mp3TrimmerFaderApplication.class, args);
	}

}

@Component
class Mp3ProcessorRunner implements CommandLineRunner {

	private static final Logger logger = LoggerFactory.getLogger(Mp3ProcessorRunner.class);

	@Override
	public void run(String... args) throws Exception {
		// Skip execution if no arguments provided (e.g., during tests)
		if (args.length == 0) {
			logger.info("No arguments provided, skipping MP3 processing");
			return;
		}

		if (args.length < 2) {
			logger.error("Usage: java -jar mp3-processor.jar <input-directory> <output-directory>");
			System.exit(1);
		}

		String inputDirectory = args[0];
		String outputDirectory = args[1];

		logger.info("Starting MP3 processing...");
		logger.info("Input directory: {}", inputDirectory);
		logger.info("Output directory: {}", outputDirectory);

		Mp3ProcessorService processor = new Mp3ProcessorService();
		processor.processDirectory(inputDirectory, outputDirectory);

		logger.info("MP3 processing completed!");
	}
}
