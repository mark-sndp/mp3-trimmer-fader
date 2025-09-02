# MP3 Processor

A Spring Boot application that processes MP3 files by renaming, trimming and applying fade effects using FFmpeg.

## Features

- **Rename**: Replaces spaces with underscores in MP3 file names
- **Trim**: Trims audio files to half their original duration
- **Fade Effects**: Applies 5-second fade-in and fade-out effects
- **Cross-platform**: Works on both Windows and Linux
- **Batch Processing**: Processes all MP3 files in the input directory

## Prerequisites

- Java 17 or higher
- FFmpeg installed and available in system PATH
- Maven (for building from source)

### Installing FFmpeg

**Windows:**
1. Download FFmpeg from https://ffmpeg.org/download.html
2. Extract and add the `bin` folder to your system PATH
3. Verify installation: `ffmpeg -version`

**Linux (Ubuntu/Debian):**
```bash
sudo apt update
sudo apt install ffmpeg
```

**Linux (CentOS/RHEL):**
```bash
sudo yum install ffmpeg
# or for newer versions:
sudo dnf install ffmpeg
```

## Building the Application

### Option 1: Using Build Scripts (Easiest)
Use build scripts that automatically detect and use the best available option:

**Windows:**
```cmd
.\build.bat
```

**Linux/Mac:**
```bash
chmod +x build.sh
./build.sh
```

### Option 2: Using Maven (Recommended)
If you have Maven installed on your system:
```bash
mvn clean package
```

### Option 3: Using Maven Wrapper
If you don't have Maven installed, you can use the Maven wrapper:
```bash
# Windows
.\mvnw.cmd clean package

# Linux/Mac
./mvnw clean package
```

**Note**: If the Maven wrapper fails to download dependencies due to network issues, use Option 1 or 2.

This creates an executable JAR file in the `target` directory: `mp3-processor-0.0.1-SNAPSHOT.jar`

## Usage

```bash
java -jar target/mp3-processor-0.0.1-SNAPSHOT.jar <input-directory> <output-directory>
```

### Parameters

- `<input-directory>`: Path to the directory containing MP3 files to process
- `<output-directory>`: Path to the directory where processed files will be saved

### Example

```bash
# Windows
java -jar target/mp3-processor-0.0.1-SNAPSHOT.jar "C:\Music\Input" "C:\Music\Output"

# Linux
java -jar target/mp3-processor-0.0.1-SNAPSHOT.jar "/home/user/music/input" "/home/user/music/output"
```

## Processing Details

The application processes each MP3 file through the following steps:

1. **File Discovery**: Scans the input directory for MP3 files
2. **Rename Processing**: Copies all files to temp directory with spaces replaced by underscores
3. **Trim Processing**: Trims all renamed files to 50% of their original duration
   - Uses codec copy (`-acodec copy`) to preserve quality without re-encoding
   - Calculates duration in integer seconds for precise trimming
   - Maintains original audio codec and quality
   - Trimmed files are stored in the temp directory with "_trimmed" suffix
4. **Fade Processing**: Applies fade effects to all trimmed files (final step):
   - Fade-in: 5 seconds from the beginning
   - Fade-out: 5 seconds before the end (calculated from trimmed file duration)
   - Preserves original bitrate and uses libmp3lame codec
   - Final processed files are saved directly to the output directory

The three-step approach (Rename → Trim → Fade) ensures that fade effects are applied to the final trimmed duration, guaranteeing that fade-out occurs at the very end of the processed audio. This processing order allows for better error handling and progress tracking.

## Error Handling

- Validates input and output directories
- Handles FFmpeg execution errors with detailed logging using SLF4J
- Implements timeout protection (60 seconds per file)
- Three-phase processing: continues with next phase even if some files fail in previous phases
- Continues processing other files if one fails

## Development

### Project Structure

```
src/main/java/com/marks/mp3/processor/
├── Mp3ProcessorApplication.java    # Main Spring Boot application
└── Mp3ProcessorService.java        # Core processing logic
```

### Building for Development

### Option 1: Using Maven
```bash
mvn spring-boot:run -Dspring-boot.run.arguments="input_dir output_dir"
```

### Option 2: Using Maven Wrapper
```bash
# Windows
.\mvnw.cmd spring-boot:run -Dspring-boot.run.arguments="input_dir output_dir"

# Linux/Mac
./mvnw spring-boot:run -Dspring-boot.run.arguments="input_dir output_dir"
```

## Troubleshooting

### Common Issues

1. **FFmpeg not found**: Ensure FFmpeg is installed and in your system PATH
2. **Permission errors**: Check read/write permissions for input and output directories
3. **Out of memory**: For large files, increase JVM heap size: `-Xmx2g`
4. **Maven wrapper network issues**: If the Maven wrapper fails to download dependencies, use a local Maven installation instead
5. **FFmpeg fade error**: The application automatically calculates proper fade timing based on file duration and preserves original bitrate and codec settings


### Logging

The application uses SLF4J with Logback for comprehensive logging:
- **INFO level**: General processing progress, results, and FFmpeg command output
- **DEBUG level**: Detailed file duration information and fade filter details
- **ERROR level**: Processing failures and error conditions
- **WARN level**: Non-critical issues like cleanup failures

#### Log File

In addition to console output, all logs are also written to a file named `mp3-trimmer-fader.log` in the same directory where the jar is run. The log file is appended to on each run, so you can review previous processing sessions.

FFmpeg output is displayed in real-time to show processing progress.

## License

This project is open source and available under the MIT License.
