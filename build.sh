#!/bin/bash
echo "Building MP3 Processor..."

# Check if Maven is available
if command -v mvn &> /dev/null; then
    echo "Using local Maven installation"
    mvn clean package -DskipTests
elif [ -f "./mvnw" ]; then
    echo "Maven not found, trying Maven wrapper"
    ./mvnw clean package -DskipTests
else
    echo "Error: Neither Maven nor Maven wrapper found!"
    exit 1
fi

if [ $? -eq 0 ]; then
    echo ""
    echo "Build successful!"
    echo "JAR file created at: target/mp3-processor-0.0.1-SNAPSHOT.jar"
    echo ""
    echo "Usage: java -jar target/mp3-processor-0.0.1-SNAPSHOT.jar <input-dir> <output-dir>"
else
    echo ""
    echo "Build failed! Please check the error messages above."
    exit 1
fi
