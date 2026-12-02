@echo off
if not exist out mkdir out
javac -encoding UTF-8 -cp lib\jocl-2.0.4.jar -d out src\*.java
echo Compilado em out\
