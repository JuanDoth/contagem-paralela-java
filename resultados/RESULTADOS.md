# Resultados gerados automaticamente

## Ambiente de teste

- Sistema: Windows 11 amd64
- Java: 25.0.1
- Núcleos lógicos da CPU: 12
- Memória máxima da JVM: 4096 MB
- GPU (OpenCL): Intel(R) Iris(R) Xe Graphics
- Palavra buscada: `a`
- Amostras por configuração: 5 (mais 1 execução de aquecimento descartada)

## Tabelas (tempo em ms; média e desvio padrão)

### Dracula-165307 (870 KB)

| Método | Configuração | Ocorrências | Média (ms) | Desvio (ms) | Mín (ms) | Máx (ms) | Kernel médio (ms) | Speedup vs serial |
|---|---|---:|---:|---:|---:|---:|---:|---:|
| SerialCPU | - | 3012 | 5.352 | 2.002 | 3.986 | 8.802 | - | 1.00x |
| ParallelCPU | threads=1 | 3012 | 4.874 | 0.366 | 4.533 | 5.495 | - | 1.10x |
| ParallelCPU | threads=2 | 3012 | 3.899 | 1.057 | 2.804 | 5.218 | - | 1.37x |
| ParallelCPU | threads=4 | 3012 | 2.772 | 0.296 | 2.351 | 3.048 | - | 1.93x |
| ParallelCPU | threads=8 | 3012 | 4.231 | 2.759 | 2.715 | 9.156 | - | 1.26x |
| ParallelCPU | threads=12 | 3012 | 3.924 | 0.727 | 3.059 | 4.827 | - | 1.36x |
| ParallelCPU | threads=16 | 3012 | 7.074 | 3.652 | 5.086 | 13.577 | - | 0.76x |
| ParallelGPU | local=32 | 3012 | 2.650 | 0.347 | 2.225 | 3.166 | 1.073 | 2.02x |
| ParallelGPU | local=64 | 3012 | 2.443 | 0.685 | 1.803 | 3.219 | 1.064 | 2.19x |
| ParallelGPU | local=128 | 3012 | 2.515 | 1.313 | 1.682 | 4.839 | 0.830 | 2.13x |
| ParallelGPU | local=256 | 3012 | 2.668 | 0.997 | 1.683 | 4.203 | 1.242 | 2.01x |

### MobyDick-217452 (1.2 MB)

| Método | Configuração | Ocorrências | Média (ms) | Desvio (ms) | Mín (ms) | Máx (ms) | Kernel médio (ms) | Speedup vs serial |
|---|---|---:|---:|---:|---:|---:|---:|---:|
| SerialCPU | - | 4805 | 5.563 | 0.133 | 5.473 | 5.798 | - | 1.00x |
| ParallelCPU | threads=1 | 4805 | 6.608 | 0.704 | 5.869 | 7.654 | - | 0.84x |
| ParallelCPU | threads=2 | 4805 | 3.883 | 0.627 | 3.256 | 4.780 | - | 1.43x |
| ParallelCPU | threads=4 | 4805 | 3.458 | 0.616 | 2.885 | 4.450 | - | 1.61x |
| ParallelCPU | threads=8 | 4805 | 4.074 | 0.597 | 3.508 | 4.888 | - | 1.37x |
| ParallelCPU | threads=12 | 4805 | 3.592 | 0.608 | 3.105 | 4.611 | - | 1.55x |
| ParallelCPU | threads=16 | 4805 | 4.503 | 0.547 | 3.970 | 5.234 | - | 1.24x |
| ParallelGPU | local=32 | 4805 | 2.472 | 0.723 | 1.729 | 3.440 | 0.975 | 2.25x |
| ParallelGPU | local=64 | 4805 | 2.634 | 1.005 | 1.836 | 4.015 | 0.989 | 2.11x |
| ParallelGPU | local=128 | 4805 | 2.685 | 1.062 | 1.843 | 4.460 | 1.243 | 2.07x |
| ParallelGPU | local=256 | 4805 | 2.978 | 0.634 | 2.088 | 3.648 | 1.232 | 1.87x |

### DonQuixote-388208 (2.1 MB)

| Método | Configuração | Ocorrências | Média (ms) | Desvio (ms) | Mín (ms) | Máx (ms) | Kernel médio (ms) | Speedup vs serial |
|---|---|---:|---:|---:|---:|---:|---:|---:|
| SerialCPU | - | 9934 | 11.867 | 1.617 | 10.840 | 14.737 | - | 1.00x |
| ParallelCPU | threads=1 | 9934 | 12.902 | 2.965 | 11.250 | 18.138 | - | 0.92x |
| ParallelCPU | threads=2 | 9934 | 14.250 | 11.216 | 6.566 | 33.486 | - | 0.83x |
| ParallelCPU | threads=4 | 9934 | 6.463 | 0.981 | 5.360 | 7.829 | - | 1.84x |
| ParallelCPU | threads=8 | 9934 | 5.741 | 1.374 | 4.709 | 8.102 | - | 2.07x |
| ParallelCPU | threads=12 | 9934 | 6.172 | 0.597 | 5.628 | 6.914 | - | 1.92x |
| ParallelCPU | threads=16 | 9934 | 6.495 | 0.397 | 6.006 | 7.107 | - | 1.83x |
| ParallelGPU | local=32 | 9934 | 3.405 | 0.862 | 2.512 | 4.647 | 1.639 | 3.48x |
| ParallelGPU | local=64 | 9934 | 4.216 | 1.136 | 2.854 | 5.636 | 2.325 | 2.81x |
| ParallelGPU | local=128 | 9934 | 3.479 | 0.799 | 2.628 | 4.320 | 1.726 | 3.41x |
| ParallelGPU | local=256 | 9934 | 3.115 | 0.808 | 2.402 | 4.238 | 1.542 | 3.81x |

## Gráficos

![01_tempo_por_arquivo.png](graficos/01_tempo_por_arquivo.png)

![02_speedup_threads.png](graficos/02_speedup_threads.png)

![03_gpu_local_size.png](graficos/03_gpu_local_size.png)

