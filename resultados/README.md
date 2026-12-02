# Pasta de resultados

Gerada por `./run.sh benchmark dados a 5` (ou `run.bat`). Conteúdo:

- `medicoes.csv`: uma linha por amostra (arquivo, tamanho, palavra, método, configuração, amostra, ocorrências, tempo_ms, kernel_ms).
- `resumo.csv`: por configuração, média, desvio padrão amostral, mínimo, máximo, tempo médio do kernel (GPU) e speedup contra a execução serial.
- `RESULTADOS.md`: ambiente de teste, avisos, tabelas e links dos gráficos, pronto para colar no README principal.
- `graficos/01_tempo_por_arquivo.png`: tempo médio de Serial, CPU paralela e GPU por arquivo.
- `graficos/02_speedup_threads.png`: speedup da CPU paralela conforme o número de threads.
- `graficos/03_gpu_local_size.png`: tempo da GPU conforme o tamanho do work-group (só é gerado se houver GPU).
