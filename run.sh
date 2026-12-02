#!/bin/sh
# Uso: ./run.sh benchmark | ./run.sh contar dados/zipf_1MB.txt de | ./run.sh gerar
java -Xmx4g -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "out:lib/jocl-2.0.4.jar" Main "$@"
