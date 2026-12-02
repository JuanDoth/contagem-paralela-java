#!/bin/sh
# Compila o projeto. Requer JDK 17+ e lib/jocl-2.0.4.jar
set -e
mkdir -p out
javac -encoding UTF-8 -cp lib/jocl-2.0.4.jar -d out src/*.java
echo "Compilado em out/"
