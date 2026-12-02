# Análise comparativa de algoritmos de contagem de palavras: Serial × CPU paralela × GPU (OpenCL)

**Disciplina:** Computação Concorrente e Paralela  
**Integrante:** Juan Doth Camerino Costa Coelho  
**Matrícula:** 2417203  
**Projeto no GitHub:** https://github.com/JuanDoth/contagem-paralela-java

---

## Resumo

Este trabalho compara o desempenho de três implementações em Java de uma mesma tarefa — contar quantas vezes uma palavra aparece em um arquivo de texto: (1) uma versão **serial** na CPU (`SerialCPU`), (2) uma versão **paralela na CPU** com *pool* de threads (`ParallelCPU`) e (3) uma versão **paralela na GPU** com OpenCL, usando a biblioteca JOCL 2.0.4 (`ParallelGPU`). Foram usados 8 textos entre 100 KB e 50 MB (3 livros reais e 5 textos sintéticos de naturezas diferentes), variando também o número de threads (1 a 16) e o tamanho do *work-group* da GPU (32 a 256). Cada configuração foi medida 5 vezes, após uma execução de aquecimento descartada, e os dados foram gravados em CSV, resumidos em tabelas e gráficos.

Nos testes, feitos em um notebook com Intel Core i5-1334U (12 threads) e GPU integrada Intel Iris Xe, a **GPU foi a mais rápida em 7 dos 8 textos**, com *speedup* de até **6,93x** sobre a versão serial. A CPU paralela chegou a **4,07x**, com melhor desempenho perto de 12 threads (o número de núcleos lógicos). No texto de 100 KB o trabalho é tão pequeno que a CPU com 2 threads venceu a GPU, e com 8 ou mais threads a CPU ficou **mais lenta que a versão serial**. O tamanho do *work-group* teve pouca influência, e o kernel da GPU respondeu por cerca de 43% a 62% do tempo total dela; o restante é transferência de dados e demais custos. Todas as versões e configurações retornaram exatamente a mesma contagem em todos os arquivos.

## Introdução

A contagem de ocorrências de uma palavra é um problema **embaraçosamente paralelo**: o texto pode ser dividido em partes independentes e os resultados parciais são apenas somados. Isso o torna um bom caso para estudar quando o paralelismo compensa e quando o custo de coordenação (criação de threads, cópia de dados para a GPU) domina.

### Definição de "palavra"

Para que as três versões contem **exatamente a mesma coisa**, o texto passa por um pré-processamento (`Texto.java`, fora da medição de tempo): normalização Unicode (NFC), conversão para minúsculas e substituição de qualquer caractere que não seja letra ou dígito por espaço. Assim, `Casa,` e `casa` são a mesma palavra, e a busca é por **palavra inteira** (buscar `de` não conta `desde`). O programa confere ao final que todas as versões e configurações retornaram o mesmo número de ocorrências e, se houver divergência, informa qual.

### Métodos

1. **SerialCPU** (`SerialCPU.java`) — um único laço percorre o vetor de bytes do texto, identifica o início de cada palavra, mede seu comprimento e compara com a palavra buscada.
2. **ParallelCPU** (`ParallelCPU.java`) — `ExecutorService` com pool fixo de *n* threads. O texto é dividido em *n* partes iguais; cada thread conta as palavras que **começam** na sua parte (uma palavra cortada na fronteira é contada só pela thread em que ela começa, então nada é contado duas vezes nem perdido). Os parciais são somados com `Future.get()`.
3. **ParallelGPU** (`ParallelGPU.java`) — kernel OpenCL via JOCL. Cada *work-item* processa um bloco de 256 bytes com a mesma regra "conta só as palavras que começam no meu bloco" e grava um contador parcial; o *host* soma os parciais. A inicialização do OpenCL (plataforma, contexto, compilação do kernel) é feita uma vez e **não** entra no tempo; entram a cópia do texto para a GPU, o kernel, a leitura dos parciais e a soma. O tempo só do kernel também é registrado (via *profiling events*) para separar o custo de transferência do custo de computação.

## Metodologia

**Implementação:** algoritmos sequencial e paralelos em Java (JDK 17+), GPU via JOCL 2.0.4.

**Framework de teste:** `Benchmark.java`. Para cada arquivo da pasta `dados/` e cada configuração:
1. 1 execução de **aquecimento** descartada (compilação JIT da JVM e, na GPU, carga do driver);
2. **N amostras** medidas (padrão N = 5; o programa recusa valores menores que 3, como exige o enunciado) com `System.nanoTime()`.

**Variáveis estudadas**

| Fator | Valores |
|---|---|
| Tamanho do texto | 100 KB, 1 MB, 10 MB, 50 MB (sintéticos) + os 3 livros das amostras (0,8 a 2,0 MB); outros `.txt` colocados em `dados/` também entram |
| Natureza do texto | textos reais das amostras do professor (`DonQuixote` em espanhol; `MobyDick` e `Dracula` em inglês); `zipf_*`: distribuição de palavras parecida com a de textos reais (palavras comuns como "de" muito frequentes); `uniforme_*`: todas as palavras do vocabulário com a mesma probabilidade |
| Nº de threads (CPU) | potências de 2 até 2× o nº de núcleos lógicos, mais o próprio nº de núcleos |
| Work-group da GPU | 32, 64, 128, 256 (limitado pelo dispositivo) |

> O número de núcleos usados pela CPU é controlado pelo número de threads do pool. A GPU não permite escolher "núcleos"; o parâmetro equivalente avaliado é o tamanho do *work-group*.

**Registro de dados:** `resultados/medicoes.csv` (uma linha por amostra) e `resultados/resumo.csv` (média, desvio padrão amostral, mín, máx, *speedup* = média serial ÷ média da configuração).

**Análise estatística:** média e desvio padrão por configuração; barras de erro nos gráficos; *speedup* em relação à versão serial; comparação do tempo total da GPU com o tempo apenas do kernel.

**Gráficos:** gerados pelo próprio programa com Java 2D/Swing (`Grafico.java`), salvos em PNG e, com `--janela`, exibidos numa janela Swing com abas (item EXTRA do enunciado).

### Biblioteca JOCL (por que e onde é usada)

**O que é:** JOCL 2.0.4 (http://www.jocl.org) é uma biblioteca que permite chamar o **OpenCL** a partir do Java. O Java, sozinho, não consegue executar código na GPU; o OpenCL é o padrão aberto (Khronos) que faz isso em GPUs de NVIDIA, AMD e Intel.

**Por que foi escolhida:** o enunciado pede a versão paralela na GPU com OpenCL e indica o uso da `jocl-2.0.4`. Ela é a ligação entre o programa Java e o driver OpenCL da placa de vídeo, e funciona com qualquer fabricante.

**Ela foi realmente usada?** Sim, mas **somente na classe `ParallelGPU.java`** (todas as importações `org.jocl.*` estão nela). Ali a JOCL é usada para: listar plataformas e escolher a GPU, criar contexto e fila de comandos, compilar o kernel OpenCL (escrito em C dentro da própria classe), criar os buffers na memória da GPU e copiar o texto para ela, disparar o kernel, ler os resultados parciais e medir o tempo do kernel (*profiling*). As versões `SerialCPU` e `ParallelCPU` **não** usam a JOCL; são Java puro.

**O que é necessário para usar:**
1. O arquivo `jocl-2.0.4.jar` na pasta `lib/` (os scripts `build` e `run` já o incluem no classpath);
2. O driver OpenCL da placa de vídeo instalado (vem com o driver da NVIDIA, AMD ou Intel).

**Sem a JOCL ou sem GPU:** sem o jar o projeto não compila. Se o jar existe, mas a máquina não tem GPU/OpenCL, o programa avisa e executa só as versões de CPU, sem inventar resultados de GPU.

**Outras bibliotecas:** nenhuma biblioteca externa além da JOCL. Todo o resto é a biblioteca padrão do próprio JDK, que não exige instalação nem download:

| Pacote do JDK | Para que é usado |
|---|---|
| `java.util.concurrent` | `ExecutorService` e `Future`: pool de threads da versão `ParallelCPU` |
| `java.nio.file`, `java.nio.charset`, `java.io` | leitura dos arquivos `.txt` e gravação dos CSVs e do `RESULTADOS.md` |
| `java.text` | normalização Unicode do texto (acentos) em `Texto.java` |
| `java.util`, `java.util.stream` | listas, mapas e cálculos de média e desvio padrão |
| `javax.swing`, `java.awt`, `javax.imageio` | gráficos: janela Swing (extra) e gravação dos PNGs |

### Como compilar e executar

**Requisitos:** JDK 17 ou superior; driver OpenCL da GPU instalado (NVIDIA/AMD/Intel); biblioteca **JOCL 2.0.4**.

**Biblioteca necessária — onde colocar:** o arquivo **`jocl-2.0.4.jar` já está incluído em `lib/`** (é o fornecido pelo professor). Se ele estiver faltando, copie o arquivo **`jocl-2.0.4.jar`** (o mesmo do material do trabalho; também disponível em http://www.jocl.org ou no Maven Central, `org.jocl:jocl:2.0.4`) para a pasta **`lib/`** do projeto, ficando `lib/jocl-2.0.4.jar`. Nada mais precisa ser instalado. Em IDE (Eclipse/IntelliJ/NetBeans): adicione esse jar ao *Build Path* / *Libraries* do projeto e marque `src/` como pasta de código-fonte.

```text
projeto/
├── lib/jocl-2.0.4.jar     <-- biblioteca JOCL (já incluída no projeto)
├── src/*.java
├── dados/                 <-- 3 livros das amostras (+ textos sintéticos gerados por `./run.sh gerar`)
├── resultados/            <-- CSVs, gráficos e RESULTADOS.md (gerados)
├── build.sh / build.bat
└── run.sh   / run.bat
```

Linux/macOS:
```bash
./build.sh
./run.sh gerar                                  # gera os textos de teste em dados/
./run.sh verificar                              # confere se os 3 métodos contam igual em textos de borda (use para testar a GPU)
./run.sh contar dados/DonQuixote-388208.txt que # uma execução dos 3 métodos (arquivo, palavra, [threads])
./run.sh benchmark dados a 5                   # experimento completo (pasta, palavra, amostras >= 3)
./run.sh benchmark dados a 5 --janela          # idem + janela Swing com os gráficos
```
Windows: use `build.bat` e `run.bat` com os mesmos argumentos.

Exemplo de saída do modo `contar` (formato pedido no enunciado):
```text
SerialCPU: 20769 ocorrências em 18.83 ms
ParallelCPU: 20769 ocorrências em 10.13 ms
ParallelGPU: 20769 ocorrências em 3.51 ms
```
*(saída real de `run.bat contar dados\DonQuixote-388208.txt que`, uma única execução; os tempos dependem da máquina. As medições do trabalho estão na seção Resultados e Discussão.)*

Se não houver GPU/OpenCL, o programa avisa e executa apenas as versões de CPU; nesse caso o gráfico 3 e as colunas da GPU **não** são gerados (nada é preenchido com dados fictícios). Para testar o kernel em um dispositivo OpenCL que não seja GPU, use `-Dopencl.tipo=ALL`.

## Resultados e Discussão

Todos os números abaixo vêm de uma única execução completa do programa (`run.bat benchmark dados a 5`) no ambiente descrito a seguir. Os dados completos estão no repositório: [`resultados/RESULTADOS.md`](resultados/RESULTADOS.md) (todas as tabelas), [`resultados/medicoes.csv`](resultados/medicoes.csv) (todas as amostras) e [`resultados/resumo.csv`](resultados/resumo.csv) (média, desvio padrão, mínimo, máximo e *speedup*). A palavra buscada foi `a`, escolhida por aparecer nos três livros (espanhol e inglês) e nos textos sintéticos. Nas tabelas, o tempo é a média de 5 amostras em milissegundos, seguida do desvio padrão (±), e *speedup* é o tempo médio serial dividido pelo tempo médio da configuração.

### Ambiente de teste

| Item | Especificação |
|---|---|
| Processador | Intel Core i5-1334U, 13ª geração: 10 núcleos e 12 processadores lógicos (2 núcleos de desempenho com hyper-threading e 8 de eficiência, conforme a especificação do processador), 1,30 GHz de base, cache L3 de 12 MB |
| Memória RAM | 16 GB DDR4 (15,7 GB utilizáveis), 2667 MT/s |
| GPU | Intel Iris Xe Graphics (integrada, compartilha a memória com a CPU), via OpenCL |
| Sistema operacional | Windows 11 (amd64) |
| Java | 25.0.1, com 4096 MB de memória máxima para a JVM (`-Xmx4g`) |
| JOCL | 2.0.4 |

### Verificação de correção

O comando `run.bat verificar` executou 1.803 casos de teste (palavras com maiúsculas, pontuação, acentos como `ação` e `coração`, palavra no início e no fim do texto e palavras cruzando as fronteiras dos blocos de 256 bytes da GPU) e obteve **0 falhas** em `SerialCPU`, `ParallelCPU` e `ParallelGPU`, terminando com "VERIFICAÇÃO OK". Além disso, o benchmark confere, a cada execução, que todas as amostras de todas as configurações contaram o mesmo valor que a execução serial do mesmo arquivo; isso ocorreu em todos os 8 arquivos. Portanto, as diferenças abaixo são apenas de desempenho, não de resultado.

### Textos usados

| Arquivo | Tamanho | Natureza |
|---|---:|---|
| `zipf_100KB`, `zipf_1MB`, `zipf_10MB`, `zipf_50MB` | 100 KB a 50 MB | sintético; palavras comuns muito mais frequentes que as raras, como em textos reais |
| `uniforme_10MB` | 10 MB | sintético; todas as palavras do vocabulário com a mesma probabilidade |
| `Dracula-165307` | 870 KB | livro real (inglês) |
| `MobyDick-217452` | 1,2 MB | livro real (inglês) |
| `DonQuixote-388208` | 2,1 MB | livro real (espanhol) |

Os textos sintéticos são gerados de forma reprodutível por `run.bat gerar` (semente fixa) e por isso não são versionados no repositório.

### Gráfico 1 — Tempo médio por arquivo (Serial × CPU × GPU)

![Gráfico 1: tempo médio por arquivo](resultados/graficos/01_tempo_por_arquivo.png)

O gráfico mostra, para cada texto (do menor para o maior), o tempo médio do `SerialCPU`, do `ParallelCPU` com 12 threads, do `ParallelGPU` com *work-group* 64 (tempo total) e o tempo só do kernel da GPU. O eixo vertical está em **escala logarítmica** (cada linha de grade vale 10x a anterior) e as barras de erro indicam o desvio padrão. Os mesmos valores em tabela:

| Arquivo | Tamanho | SerialCPU (ms) | ParallelCPU 12 threads (ms) | Speedup | ParallelGPU local=64 (ms) | Speedup |
|---|---:|---:|---:|---:|---:|---:|
| zipf_100KB | 100 KB | 0,860 ± 0,145 | 1,463 ± 0,148 | 0,59x | 0,644 ± 0,078 | 1,34x |
| Dracula-165307 | 870 KB | 2,633 ± 0,594 | 2,082 ± 0,533 | 1,26x | 0,799 ± 0,138 | 3,29x |
| zipf_1MB | 1,0 MB | 3,678 ± 0,105 | 2,038 ± 0,156 | 1,80x | 0,985 ± 0,101 | 3,74x |
| MobyDick-217452 | 1,2 MB | 3,167 ± 0,126 | 1,820 ± 0,170 | 1,74x | 0,967 ± 0,481 | 3,28x |
| DonQuixote-388208 | 2,1 MB | 6,027 ± 0,091 | 2,720 ± 0,213 | 2,22x | 1,622 ± 0,326 | 3,72x |
| zipf_10MB | 10,0 MB | 36,193 ± 0,134 | 8,890 ± 0,866 | 4,07x | 5,274 ± 0,314 | 6,86x |
| uniforme_10MB | 10,0 MB | 27,754 ± 0,320 | 7,552 ± 0,626 | 3,68x | 4,534 ± 0,139 | 6,12x |
| zipf_50MB | 50,0 MB | 182,693 ± 2,600 | 71,056 ± 3,372 | 2,57x | 34,718 ± 4,683 | 5,26x |

A GPU (tempo total) foi mais rápida que o serial e que a CPU com 12 threads em todos os arquivos. A diferença cresce com o tamanho: em 50 MB, o serial levou 182,7 ms, a CPU 71,1 ms e a GPU 34,7 ms. Para ver a melhor configuração de cada método (e não só as duas fixas do gráfico):

| Arquivo | Melhor ParallelCPU | Speedup | Melhor ParallelGPU | Speedup | Mais rápido |
|---|---|---:|---|---:|---|
| zipf_100KB | 2 threads: 0,480 ms | 1,79x | local=128: 0,641 ms | 1,34x | **ParallelCPU (2 threads)** |
| Dracula-165307 | 8 threads: 1,748 ms | 1,51x | local=256: 0,795 ms | 3,31x | **ParallelGPU** |
| zipf_1MB | 8 ou 12 threads: 2,038 ms | 1,80x | local=128: 0,971 ms | 3,79x | **ParallelGPU** |
| MobyDick-217452 | 12 threads: 1,820 ms | 1,74x | local=64: 0,967 ms | 3,28x | **ParallelGPU** |
| DonQuixote-388208 | 12 threads: 2,720 ms | 2,22x | local=128: 1,090 ms | 5,53x | **ParallelGPU** |
| zipf_10MB | 12 threads: 8,890 ms | 4,07x | local=32: 5,220 ms | 6,93x | **ParallelGPU** |
| uniforme_10MB | 16 threads: 7,107 ms | 3,91x | local=64: 4,534 ms | 6,12x | **ParallelGPU** |
| zipf_50MB | 12 threads: 71,056 ms | 2,57x | local=128: 31,675 ms | 5,77x | **ParallelGPU** |

Pontos importantes:

- **Texto muito pequeno (100 KB):** o trabalho dura menos de 1 ms, então o custo de criar threads e de preparar a GPU pesa. A CPU com 12 threads ficou **mais lenta que o serial** (0,59x), e a vencedora foi a CPU com 2 threads (0,480 ms), à frente da GPU (0,641 ms).
- **A partir de cerca de 1 MB:** a GPU passa a ser a mais rápida, com *speedup* de 3x a 7x, e a CPU paralela mantém 1,7x a 4x.
- **Maior speedup do experimento:** 6,93x da GPU (`local=32`) em `zipf_10MB`; entre as CPUs, 4,07x com 12 threads no mesmo arquivo.
- **Tempos absolutos são pequenos:** mesmo em 50 MB o serial levou menos de 0,2 s. Para esta tarefa, o paralelismo só dá ganhos que um usuário notaria em textos muito maiores ou em muitas buscas repetidas.

### Gráfico 2 — Speedup da CPU paralela × número de threads

![Gráfico 2: speedup da CPU paralela](resultados/graficos/02_speedup_threads.png)

Cada linha é um texto e mostra quanto a versão paralela foi mais rápida que a serial (valor 1 = igual; abaixo de 1 = mais lenta) conforme o número de threads aumenta. Valores de alguns textos:

| Arquivo | 1 | 2 | 4 | 8 | 12 | 16 |
|---|---:|---:|---:|---:|---:|---:|
| `zipf_100KB` | 1,04x | 1,79x | 1,25x | 0,36x | 0,59x | 0,46x |
| `zipf_10MB` | 0,88x | 1,40x | 2,47x | 3,60x | 4,07x | 3,94x |
| `uniforme_10MB` | 0,99x | 1,80x | 2,50x | 2,91x | 3,68x | 3,91x |
| `zipf_50MB` | 0,99x | 1,84x | 1,61x | 2,26x | 2,57x | 2,08x |

- **Com 1 thread** o resultado é praticamente igual ao serial (0,88x a 1,04x): a diferença é o custo de criar o *pool*.
- **Textos grandes (10 MB):** o *speedup* cresce até cerca de 12 threads, que é o número de núcleos lógicos do processador, e depois estabiliza ou cai (16 threads ficou igual ou pior que 12 na maioria dos arquivos).
- **Ganho bem abaixo do ideal:** com 12 threads o máximo foi 4,07x, longe de 12x. Há três razões prováveis: o processador mistura 2 núcleos de desempenho com 8 de eficiência (mais lentos), os núcleos lógicos do hyper-threading não equivalem a núcleos completos, e a tarefa percorre uma grande quantidade de bytes, o que a deixa limitada pela velocidade da memória. Essas são explicações plausíveis, não medidas separadamente neste trabalho.
- **Texto de 50 MB com speedup menor que o de 10 MB** (2,57x contra 4,07x): uma hipótese é que o texto de 10 MB cabe quase todo no cache L3 de 12 MB, enquanto o de 50 MB depende mais da memória principal. Isso não foi testado.
- **Texto pequeno (100 KB):** com 8 ou mais threads o resultado é pior que o serial, porque o custo de criar e coordenar threads supera o trabalho. Há também muita variação nesse ponto (com 8 threads, 2,415 ± 2,736 ms).

### Gráfico 3 — GPU: tempo × tamanho do work-group

![Gráfico 3: GPU e tamanho do work-group](resultados/graficos/03_gpu_local_size.png)

O gráfico mostra o tempo total da GPU para *work-groups* de 32, 64, 128 e 256 em cada texto (escala logarítmica). As linhas ficam **quase horizontais**: o tamanho do *work-group* tem pouca influência. Em `zipf_10MB`, por exemplo, os tempos ficaram entre 5,220 e 5,573 ms (cerca de 7% de diferença) e, em `zipf_50MB`, entre 31,675 ms (`local=128`) e 38,183 ms (`local=32`), mas esse último tem desvio de 5,959 ms. O melhor valor mudou de arquivo para arquivo (32, 64, 128 ou 256), sem um vencedor consistente, o que indica que as diferenças estão perto do ruído de medição. Uma explicação provável é que cada *work-item* processa 256 bytes de forma independente, sem memória local nem sincronização, de modo que o tamanho do grupo só altera como o trabalho é agendado.

Também foi separado o tempo do kernel do tempo total da GPU (com `local=64`):

| Arquivo | Tempo total (ms) | Só kernel (ms) | Kernel / total | Transferência e demais custos |
|---|---:|---:|---:|---:|
| zipf_100KB | 0,644 | 0,358 | 56% | 44% |
| Dracula-165307 | 0,799 | 0,367 | 46% | 54% |
| zipf_1MB | 0,985 | 0,428 | 43% | 57% |
| MobyDick-217452 | 0,967 | 0,573 | 59% | 41% |
| DonQuixote-388208 | 1,622 | 0,889 | 55% | 45% |
| zipf_10MB | 5,274 | 3,248 | 62% | 38% |
| uniforme_10MB | 4,534 | 2,715 | 60% | 40% |
| zipf_50MB | 34,718 | 18,659 | 54% | 46% |

O kernel representa entre cerca de 43% e 62% do tempo total; o restante é cópia do texto para a GPU, criação dos *buffers*, leitura dos resultados parciais e soma no processador. Comparando apenas o kernel com o serial, o ganho seria de aproximadamente 10x em 50 MB (182,7 ms contra 18,7 ms) e 11x em `zipf_10MB`, contra 5,3x e 6,9x quando se conta o tempo total. Ou seja, a transferência consome uma parte importante do ganho. Como a Iris Xe é integrada e divide a memória com a CPU, esse custo tende a ser menor do que seria em uma GPU dedicada, ligada por PCIe.

### Natureza dos textos: Zipf × uniforme × livros reais

Em 10 MB (mesmo tamanho), o texto Zipf foi mais lento que o uniforme em todos os métodos: serial 36,193 ms contra 27,754 ms (cerca de 30% a mais), CPU com 12 threads 8,890 ms contra 7,552 ms e GPU com `local=64` 5,274 ms contra 4,534 ms. A ordem dos métodos, porém, não mudou: a GPU foi a mais rápida, depois a CPU paralela e por último o serial, com *speedups* parecidos (CPU 4,07x e 3,68x; GPU 6,86x e 6,12x). **Atenção:** essa comparação mistura dois fatores, pois a palavra `a` aparece 242.488 vezes no texto Zipf e só 14.372 vezes no uniforme, e os textos também diferem na quantidade de palavras curtas. Os experimentos realizados não separam esses efeitos. Os livros reais (0,9 a 2,1 MB) tiveram o mesmo comportamento geral dos textos sintéticos de tamanho semelhante.

### Limitações

- Todos os testes foram feitos em **uma única máquina** (notebook, GPU integrada), em ambiente sem isolamento (sistema operacional e outros programas ativos), portanto os valores absolutos mudam de máquina para máquina, e os *speedups* de uma GPU dedicada seriam diferentes.
- Nos textos pequenos, as medições duram poucos milissegundos e o ruído pesa; por isso as conclusões principais se baseiam nos textos de 10 MB e 50 MB.
- A tabela de "melhor configuração" escolhe, depois da medição, a melhor entre várias configurações, o que favorece levemente o resultado de cada método.
- O tempo medido não inclui a leitura do arquivo nem o pré-processamento do texto (minúsculas e remoção de pontuação), que na prática também custam; a inicialização do OpenCL também não é contada. Já o tempo do `ParallelCPU` inclui a criação do *pool* de threads.
- Foi buscada uma única palavra (`a`); outras palavras (mais longas ou mais raras) podem ter outro comportamento.

## Conclusão

O trabalho implementou e comparou três formas de contar palavras (serial, CPU paralela e GPU com OpenCL), todas com resultados idênticos, confirmados por 1.803 casos de teste e pela conferência automática em cada execução. Com base nos testes feitos neste computador:

- **Qual meio é melhor:** a **GPU** foi a mais rápida em 7 dos 8 textos (de 870 KB a 50 MB), com *speedup* entre 3,3x e 6,9x sobre o serial. Em 100 KB, a **CPU com 2 threads** venceu. A CPU paralela com um número adequado de threads superou o serial em todos os textos a partir de cerca de 1 MB (1,7x a 4,1x).
- **Efeito do tamanho do texto:** quanto maior o texto, maior o ganho do paralelismo. Em textos muito pequenos (cerca de 100 KB) os custos fixos (criar threads, preparar a GPU) dominam, e usar muitas threads é pior do que não paralelizar.
- **Efeito do número de núcleos/threads:** o melhor desempenho ficou perto do número de núcleos lógicos (8 a 12 threads); passar disso (16) não ajudou. O ganho máximo da CPU (4,07x) ficou bem abaixo do ideal de 12x, o que é compatível com um processador de núcleos mistos e com o limite de memória.
- **Efeito do work-group da GPU:** pequeno; não houve um tamanho melhor de forma consistente.
- **Custo da GPU:** só 43% a 62% do tempo total da GPU é o kernel; o restante é transferência e demais custos, que reduzem o ganho de cerca de 10x (só kernel) para cerca de 5x a 7x (total).
- **Natureza dos textos:** não alterou a ordem entre os métodos; textos com muitas ocorrências da palavra e muitas palavras curtas foram mais lentos, mas o experimento não separa as duas causas.

Em termos práticos, para esta tarefa o paralelismo só se justifica com textos de alguns megabytes ou mais (ou com muitas buscas repetidas), já que em textos pequenos o tempo é de poucos milissegundos de qualquer forma. Como trabalhos futuros, sugere-se repetir os testes em outras máquinas (inclusive com GPU dedicada), usar textos maiores, buscar várias palavras de uma só vez mantendo o texto na memória da GPU e incluir o tempo de leitura e de pré-processamento na medição.

## Referências

- Documentação do JOCL — Java bindings for OpenCL: http://www.jocl.org
- Khronos Group. *The OpenCL Specification*: https://www.khronos.org/opencl/
- Oracle. *Java SE Documentation — `java.util.concurrent` (ExecutorService, Future)*: https://docs.oracle.com/en/java/javase/
- Amdahl, G. M. *Validity of the single processor approach to achieving large scale computing capabilities.* AFIPS, 1967.
- Material da disciplina e amostras fornecidas pelo professor.

## Anexos — Códigos das implementações

Repositório com o projeto completo: **https://github.com/JuanDoth/contagem-paralela-java**

### SerialCPU.java
```java
// Versão serial: um laço percorre o texto e compara cada palavra com a buscada.
public final class SerialCPU {

    private SerialCPU() {
    }

    static boolean ePalavra(byte b) {
        return (b >= 'a' && b <= 'z') || (b >= '0' && b <= '9') || b < 0;
    }

    // Conta as palavras que COMEÇAM em [ini, fim); assim os blocos paralelos não duplicam nem perdem palavras cortadas.
    static long contarIntervalo(byte[] t, byte[] p, int ini, int fim) {
        final int n = t.length;
        long cont = 0;
        int i = ini;
        while (i < fim) {
            if (ePalavra(t[i]) && (i == 0 || !ePalavra(t[i - 1]))) {
                int j = i + 1;
                while (j < n && ePalavra(t[j])) {
                    j++;
                }
                if (j - i == p.length && iguais(t, i, p)) {
                    cont++;
                }
                i = j;
            } else {
                i++;
            }
        }
        return cont;
    }

    private static boolean iguais(byte[] t, int pos, byte[] p) {
        for (int k = 0; k < p.length; k++) {
            if (t[pos + k] != p[k]) {
                return false;
            }
        }
        return true;
    }

    public static Resultado executar(byte[] texto, byte[] palavra) {
        long t0 = System.nanoTime();
        long c = contarIntervalo(texto, palavra, 0, texto.length);
        double ms = (System.nanoTime() - t0) / 1e6;
        return new Resultado(c, ms, Double.NaN);
    }
}
```

### ParallelCPU.java
```java
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

// Versão paralela: pool fixo de threads, cada uma conta uma parte do texto.
public final class ParallelCPU {

    private ParallelCPU() {
    }

    public static Resultado executar(byte[] texto, byte[] palavra, int threads) throws Exception {
        long t0 = System.nanoTime();
        if (threads < 1) {
            throw new IllegalArgumentException("O número de threads deve ser maior que zero (recebido: " + threads + ").");
        }
        final int n = texto.length;
        final int tam = (n + threads - 1) / threads;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        long total = 0;
        try {
            List<Future<Long>> futuros = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                final int ini = i * tam;
                final int fim = Math.min(n, ini + tam);
                if (ini >= n) {
                    break;
                }
                Callable<Long> tarefa = () -> SerialCPU.contarIntervalo(texto, palavra, ini, fim);
                futuros.add(pool.submit(tarefa));
            }
            for (Future<Long> f : futuros) {
                total += f.get();
            }
        } finally {
            pool.shutdown();
        }
        double ms = (System.nanoTime() - t0) / 1e6;
        return new Resultado(total, ms, Double.NaN);
    }
}
```

### ParallelGPU.java
```java
import static org.jocl.CL.*;

import java.util.ArrayList;
import java.util.List;
import org.jocl.CL;
import org.jocl.Pointer;
import org.jocl.Sizeof;
import org.jocl.cl_command_queue;
import org.jocl.cl_context;
import org.jocl.cl_context_properties;
import org.jocl.cl_device_id;
import org.jocl.cl_event;
import org.jocl.cl_kernel;
import org.jocl.cl_mem;
import org.jocl.cl_platform_id;
import org.jocl.cl_program;

// Versão paralela na GPU (OpenCL/JOCL). Cada work-item conta as palavras que começam no seu bloco.
// A inicialização não entra no tempo; entram cópia para a GPU, kernel, leitura e soma dos parciais.
public final class ParallelGPU implements AutoCloseable {

    static final int BYTES_POR_ITEM = 256;

    private static final String KERNEL =
            "inline int ePalavra(uchar c) {\n"
          + "    return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c >= 128;\n"
          + "}\n"
          + "__kernel void contar(__global const uchar* t, const int n,\n"
          + "                     __global const uchar* p, const int plen,\n"
          + "                     const int bloco, __global int* saida) {\n"
          + "    int gid = get_global_id(0);\n"
          + "    long ini64 = (long)gid * bloco;\n"
          + "    if (ini64 >= n) { saida[gid] = 0; return; }\n"
          + "    int i = (int)ini64;\n"
          + "    int fim = min(i + bloco, n);\n"
          + "    int cont = 0;\n"
          + "    while (i < fim) {\n"
          + "        if (ePalavra(t[i]) && (i == 0 || !ePalavra(t[i - 1]))) {\n"
          + "            int j = i + 1;\n"
          + "            while (j < n && ePalavra(t[j])) j++;\n"
          + "            if (j - i == plen) {\n"
          + "                int ok = 1;\n"
          + "                for (int k = 0; k < plen; k++) { if (t[i + k] != p[k]) { ok = 0; break; } }\n"
          + "                cont += ok;\n"
          + "            }\n"
          + "            i = j;\n"
          + "        } else {\n"
          + "            i++;\n"
          + "        }\n"
          + "    }\n"
          + "    saida[gid] = cont;\n"
          + "}\n";

    private cl_device_id dispositivo;
    private cl_context contexto;
    private cl_command_queue fila;
    private cl_program programa;
    private cl_kernel kernel;
    private String nomeDispositivo;
    private long limiteGrupo;
    private long maxAlocacao;

    // Usa a primeira GPU OpenCL encontrada (-Dopencl.tipo=ALL aceita qualquer dispositivo).
    public ParallelGPU() {
        CL.setExceptionsEnabled(true);
        long tipo = "ALL".equalsIgnoreCase(System.getProperty("opencl.tipo", "GPU"))
                ? CL_DEVICE_TYPE_ALL : CL_DEVICE_TYPE_GPU;

        int[] np = new int[1];
        clGetPlatformIDs(0, null, np);
        cl_platform_id[] plataformas = new cl_platform_id[np[0]];
        clGetPlatformIDs(plataformas.length, plataformas, null);

        cl_platform_id plat = null;
        for (cl_platform_id pl : plataformas) {
            try {
                int[] nd = new int[1];
                clGetDeviceIDs(pl, tipo, 0, null, nd);
                if (nd[0] > 0) {
                    cl_device_id[] ds = new cl_device_id[nd[0]];
                    clGetDeviceIDs(pl, tipo, ds.length, ds, null);
                    plat = pl;
                    dispositivo = ds[0];
                    break;
                }
            } catch (org.jocl.CLException e) {
                // plataforma sem dispositivo do tipo pedido
            }
        }
        if (dispositivo == null) {
            throw new IllegalStateException("Nenhuma GPU com suporte a OpenCL foi encontrada.");
        }

        try {
            nomeDispositivo = textoInfo(dispositivo, CL_DEVICE_NAME);
            maxAlocacao = longInfo(dispositivo, CL_DEVICE_MAX_MEM_ALLOC_SIZE, Sizeof.cl_ulong);
            long maxDispositivo = longInfo(dispositivo, CL_DEVICE_MAX_WORK_GROUP_SIZE, Sizeof.size_t);

            cl_context_properties props = new cl_context_properties();
            props.addProperty(CL_CONTEXT_PLATFORM, plat);
            contexto = clCreateContext(props, 1, new cl_device_id[] {dispositivo}, null, null, null);
            fila = clCreateCommandQueue(contexto, dispositivo, CL_QUEUE_PROFILING_ENABLE, null);
            programa = clCreateProgramWithSource(contexto, 1, new String[] {KERNEL}, null, null);
            try {
                clBuildProgram(programa, 0, null, null, null, null);
            } catch (org.jocl.CLException e) {
                throw new IllegalStateException("Erro ao compilar o kernel OpenCL:\n" + logCompilacao(), e);
            }
            kernel = clCreateKernel(programa, "contar", null);

            // o limite real do work-group é o do KERNEL, que pode ser menor que o do dispositivo
            long[] v = new long[1];
            clGetKernelWorkGroupInfo(kernel, dispositivo, CL_KERNEL_WORK_GROUP_SIZE, Sizeof.size_t, Pointer.to(v), null);
            limiteGrupo = Math.min(maxDispositivo, v[0]);
        } catch (RuntimeException e) {
            close();
            throw e;
        }
    }

    public String nome() {
        return nomeDispositivo;
    }

    // Tamanhos de work-group testados que o kernel realmente suporta neste dispositivo.
    public List<Integer> locaisSuportados() {
        List<Integer> l = new ArrayList<>();
        for (int v : new int[] {32, 64, 128, 256}) {
            if (v <= limiteGrupo) {
                l.add(v);
            }
        }
        if (l.isEmpty()) {
            l.add((int) Math.max(1, limiteGrupo));
        }
        return l;
    }

    public int localPadrao() {
        List<Integer> l = locaisSuportados();
        return l.contains(64) ? 64 : l.get(l.size() - 1);
    }

    public Resultado executar(byte[] texto, byte[] palavra, int local) {
        final int n = texto.length;
        if (local < 1 || local > limiteGrupo) {
            throw new IllegalArgumentException("Work-group " + local + " não suportado (máximo do kernel: "
                    + limiteGrupo + ").");
        }
        if (n == 0) {
            return new Resultado(0, 0, 0);
        }
        if (n > maxAlocacao) {
            throw new IllegalArgumentException("Texto (" + n + " bytes) maior que a alocação máxima da GPU ("
                    + maxAlocacao + " bytes).");
        }

        long t0 = System.nanoTime();
        long itens = (n + BYTES_POR_ITEM - 1L) / BYTES_POR_ITEM;
        long global = ((itens + local - 1) / local) * local;

        cl_mem memTexto = null;
        cl_mem memPalavra = null;
        cl_mem memSaida = null;
        cl_event evento = new cl_event();
        try {
            memTexto = clCreateBuffer(contexto, CL_MEM_READ_ONLY | CL_MEM_COPY_HOST_PTR, n, Pointer.to(texto), null);
            memPalavra = clCreateBuffer(contexto, CL_MEM_READ_ONLY | CL_MEM_COPY_HOST_PTR,
                    palavra.length, Pointer.to(palavra), null);
            memSaida = clCreateBuffer(contexto, CL_MEM_WRITE_ONLY, (long) Sizeof.cl_int * global, null, null);

            clSetKernelArg(kernel, 0, Sizeof.cl_mem, Pointer.to(memTexto));
            clSetKernelArg(kernel, 1, Sizeof.cl_int, Pointer.to(new int[] {n}));
            clSetKernelArg(kernel, 2, Sizeof.cl_mem, Pointer.to(memPalavra));
            clSetKernelArg(kernel, 3, Sizeof.cl_int, Pointer.to(new int[] {palavra.length}));
            clSetKernelArg(kernel, 4, Sizeof.cl_int, Pointer.to(new int[] {BYTES_POR_ITEM}));
            clSetKernelArg(kernel, 5, Sizeof.cl_mem, Pointer.to(memSaida));

            clEnqueueNDRangeKernel(fila, kernel, 1, null, new long[] {global}, new long[] {local}, 0, null, evento);
            clWaitForEvents(1, new cl_event[] {evento});

            int[] parciais = new int[(int) global];
            clEnqueueReadBuffer(fila, memSaida, CL_TRUE, 0, (long) Sizeof.cl_int * global,
                    Pointer.to(parciais), 0, null, null);

            long total = 0;
            for (int v : parciais) {
                total += v;
            }
            double ms = (System.nanoTime() - t0) / 1e6;

            long[] ini = new long[1];
            long[] fim = new long[1];
            clGetEventProfilingInfo(evento, CL_PROFILING_COMMAND_START, Sizeof.cl_ulong, Pointer.to(ini), null);
            clGetEventProfilingInfo(evento, CL_PROFILING_COMMAND_END, Sizeof.cl_ulong, Pointer.to(fim), null);
            return new Resultado(total, ms, (fim[0] - ini[0]) / 1e6);
        } finally {
            clReleaseEvent(evento);
            if (memTexto != null) {
                clReleaseMemObject(memTexto);
            }
            if (memPalavra != null) {
                clReleaseMemObject(memPalavra);
            }
            if (memSaida != null) {
                clReleaseMemObject(memSaida);
            }
        }
    }

    @Override
    public void close() {
        if (kernel != null) {
            clReleaseKernel(kernel);
            kernel = null;
        }
        if (programa != null) {
            clReleaseProgram(programa);
            programa = null;
        }
        if (fila != null) {
            clReleaseCommandQueue(fila);
            fila = null;
        }
        if (contexto != null) {
            clReleaseContext(contexto);
            contexto = null;
        }
    }

    private String logCompilacao() {
        long[] tam = new long[1];
        clGetProgramBuildInfo(programa, dispositivo, CL_PROGRAM_BUILD_LOG, 0, null, tam);
        byte[] log = new byte[(int) tam[0]];
        clGetProgramBuildInfo(programa, dispositivo, CL_PROGRAM_BUILD_LOG, log.length, Pointer.to(log), null);
        return new String(log);
    }

    private static String textoInfo(cl_device_id dev, int parametro) {
        long[] tam = new long[1];
        clGetDeviceInfo(dev, parametro, 0, null, tam);
        byte[] buf = new byte[(int) tam[0]];
        clGetDeviceInfo(dev, parametro, buf.length, Pointer.to(buf), null);
        return new String(buf, 0, buf.length - 1).trim();
    }

    private static long longInfo(cl_device_id dev, int parametro, int tamanhoTipo) {
        long[] v = new long[1];
        clGetDeviceInfo(dev, parametro, tamanhoTipo, Pointer.to(v), null);
        return v[0];
    }
}
```

### Texto.java
```java
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;

// Pré-processamento (fora do tempo medido): minúsculas e tudo que não é letra/dígito vira espaço.
public final class Texto {

    private Texto() {
    }

    public static byte[] carregar(Path arquivo) throws IOException {
        byte[] bruto = Files.readAllBytes(arquivo);
        String s;
        try {
            s = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bruto)).toString();
        } catch (CharacterCodingException e) {
            s = new String(bruto, StandardCharsets.ISO_8859_1);
        }
        return normalizar(s);
    }

    public static byte[] normalizar(String s) {
        s = Normalizer.normalize(s, Normalizer.Form.NFC);
        StringBuilder sb = new StringBuilder(s.length());
        s.codePoints().forEach(cp -> {
            if (Character.isLetterOrDigit(cp)) {
                sb.appendCodePoint(Character.toLowerCase(cp));
            } else {
                sb.append(' ');
            }
        });
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    public static byte[] palavra(String p) {
        String n = new String(normalizar(p.trim()), StandardCharsets.UTF_8).trim();
        if (n.isEmpty() || n.indexOf(' ') >= 0) {
            throw new IllegalArgumentException("Informe uma única palavra (apenas letras/dígitos): '" + p + "'");
        }
        return n.getBytes(StandardCharsets.UTF_8);
    }
}
```

### Benchmark.java
```java
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

// Executa Serial, ParallelCPU (varia threads) e ParallelGPU (varia work-group) e grava CSVs, PNGs e RESULTADOS.md.
public final class Benchmark {

    static final int MIN_AMOSTRAS = 3;

    record Medicao(String arquivo, long bytes, String palavra, String metodo, String config,
                   int amostra, long ocorrencias, double tempoMs, double kernelMs) {
    }

    record Resumo(String arquivo, long bytes, String metodo, String config, int n, double media,
                  double desvio, double min, double max, double kernelMedia, long ocorrencias,
                  double speedup) {
    }

    interface Execucao {
        Resultado run() throws Exception;
    }

    private Benchmark() {
    }

    public static void executar(Path dados, Path saida, String palavra, int amostras, boolean janela)
            throws Exception {
        if (amostras < MIN_AMOSTRAS) {
            throw new IllegalArgumentException("O número de amostras deve ser no mínimo " + MIN_AMOSTRAS
                    + " (recebido: " + amostras + ").");
        }
        final byte[] p = Texto.palavra(palavra);
        List<Path> arquivos = listar(dados);
        if (arquivos.isEmpty()) {
            GeradorTexto.gerarPadrao(dados);
            arquivos = listar(dados);
        }
        final int nucleos = Runtime.getRuntime().availableProcessors();
        final List<Integer> threads = configThreads(nucleos);

        final ParallelGPU gpu = tentarGpu();
        final List<Integer> locais = gpu == null ? List.of() : gpu.locaisSuportados();
        final int localPadrao = gpu == null ? 0 : gpu.localPadrao();

        System.out.println("Núcleos lógicos: " + nucleos + " | threads testadas: " + threads);
        System.out.println("GPU: " + (gpu == null ? "indisponível" : gpu.nome() + " | work-groups: " + locais));
        System.out.println("Palavra: '" + palavra + "' | amostras por configuração: " + amostras);

        List<Medicao> med = new ArrayList<>();
        List<String> avisos = new ArrayList<>();
        try {
            for (Path a : arquivos) {
                final byte[] t = Texto.carregar(a);
                final String nome = a.getFileName().toString().replaceFirst("(?i)\\.txt$", "");
                final long bytes = Files.size(a);
                System.out.println("\n== " + nome + " (" + tamanho(bytes) + ") ==");

                medir(med, nome, bytes, palavra, "SerialCPU", "-", amostras, () -> SerialCPU.executar(t, p));
                for (int th : threads) {
                    medir(med, nome, bytes, palavra, "ParallelCPU", "threads=" + th, amostras,
                            () -> ParallelCPU.executar(t, p, th));
                }
                if (gpu != null) {
                    for (int l : locais) {
                        try {
                            medir(med, nome, bytes, palavra, "ParallelGPU", "local=" + l, amostras,
                                    () -> gpu.executar(t, p, l));
                        } catch (Exception e) {
                            String msg = nome + ": ParallelGPU local=" + l + " falhou e foi descartada (" + e.getMessage() + ")";
                            System.out.println("  AVISO: " + msg);
                            avisos.add(msg);
                        }
                    }
                }
            }
        } finally {
            if (gpu != null) {
                gpu.close();
            }
        }

        final boolean gpuComDados = med.stream().anyMatch(m -> m.metodo().equals("ParallelGPU"));
        if (gpu == null) {
            avisos.add("GPU/OpenCL indisponível: resultados e gráfico da GPU não foram gerados.");
        } else if (!gpuComDados) {
            avisos.add("Nenhuma execução da GPU foi concluída: resultados e gráfico da GPU não foram gerados.");
        }
        avisos.addAll(verificarConsistencia(med));

        Files.createDirectories(saida.resolve("graficos"));
        gravarCsvMedicoes(med, saida.resolve("medicoes.csv"));
        List<Resumo> resumos = resumir(med);
        gravarCsvResumo(resumos, saida.resolve("resumo.csv"));

        Map<String, Grafico> graficos = criarGraficos(resumos, nucleos, threads, locais, localPadrao, gpuComDados);
        for (var e : graficos.entrySet()) {
            e.getValue().salvarPng(saida.resolve("graficos").resolve(e.getKey()), 1000, 600);
        }
        gravarMarkdown(resumos, saida.resolve("RESULTADOS.md"), palavra, amostras, nucleos,
                gpu == null ? null : gpu.nome(), new ArrayList<>(graficos.keySet()), avisos);

        System.out.println();
        avisos.forEach(a -> System.out.println("AVISO: " + a));
        System.out.println("Arquivos gerados em " + saida.toAbsolutePath()
                + ": medicoes.csv, resumo.csv, RESULTADOS.md, graficos/ (" + graficos.size() + " gráficos)");
        if (janela) {
            Grafico.mostrarJanela(new ArrayList<>(graficos.values()));
        }
    }

    // As amostras só são gravadas se TODAS concluírem, para não deixar configurações incompletas nos CSVs.
    private static void medir(List<Medicao> out, String arq, long bytes, String pal, String metodo,
                              String cfg, int amostras, Execucao ex) throws Exception {
        ex.run(); // aquecimento descartado (JIT / driver)
        List<Medicao> tmp = new ArrayList<>();
        double soma = 0;
        long oc = 0;
        for (int s = 1; s <= amostras; s++) {
            Resultado r = ex.run();
            tmp.add(new Medicao(arq, bytes, pal, metodo, cfg, s, r.ocorrencias(), r.tempoMs(), r.kernelMs()));
            soma += r.tempoMs();
            oc = r.ocorrencias();
        }
        out.addAll(tmp);
        System.out.printf(Locale.ROOT, "  %-12s %-11s %9d ocorrências | média %.3f ms%n", metodo, cfg, oc, soma / amostras);
    }

    private static ParallelGPU tentarGpu() {
        try {
            return new ParallelGPU();
        } catch (Throwable e) {
            System.out.println("GPU/OpenCL indisponível (" + e + "). Seguindo apenas com CPU.");
            return null;
        }
    }

    // Potências de 2 até 2x o número de núcleos lógicos, mais o próprio número de núcleos.
    static List<Integer> configThreads(int nucleos) {
        TreeSet<Integer> s = new TreeSet<>();
        for (int t = 1; t <= 2 * nucleos; t *= 2) {
            s.add(t);
        }
        s.add(nucleos);
        return new ArrayList<>(s);
    }

    private static List<Path> listar(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) {
            return new ArrayList<>();
        }
        try (Stream<Path> st = Files.list(dir)) {
            return st.filter(f -> f.getFileName().toString().toLowerCase().endsWith(".txt"))
                    .sorted((a, b) -> {
                        try {
                            return Long.compare(Files.size(a), Files.size(b));
                        } catch (IOException e) {
                            return 0;
                        }
                    }).collect(Collectors.toList());
        }
    }

    // Compara toda amostra com a contagem da execução serial do mesmo arquivo e diz quem divergiu.
    private static List<String> verificarConsistencia(List<Medicao> med) {
        Map<String, Long> serial = new HashMap<>();
        for (Medicao m : med) {
            if (m.metodo().equals("SerialCPU")) {
                serial.putIfAbsent(m.arquivo(), m.ocorrencias());
            }
        }
        TreeSet<String> div = new TreeSet<>();
        for (Medicao m : med) {
            Long ref = serial.get(m.arquivo());
            if (ref != null && ref.longValue() != m.ocorrencias()) {
                div.add("DIVERGÊNCIA em " + m.arquivo() + ": " + m.metodo() + " " + m.config() + " contou "
                        + m.ocorrencias() + " (serial: " + ref + ")");
            }
        }
        if (div.isEmpty()) {
            System.out.println("\nVerificação: todos os métodos e configurações contaram o mesmo valor em cada arquivo.");
        }
        return new ArrayList<>(div);
    }

    private static List<Resumo> resumir(List<Medicao> med) {
        Map<String, List<Medicao>> grupos = new LinkedHashMap<>();
        for (Medicao m : med) {
            grupos.computeIfAbsent(m.arquivo() + "|" + m.metodo() + "|" + m.config(), k -> new ArrayList<>()).add(m);
        }
        Map<String, Double> serial = new HashMap<>();
        for (List<Medicao> g : grupos.values()) {
            if (g.get(0).metodo().equals("SerialCPU")) {
                serial.put(g.get(0).arquivo(), media(g.stream().mapToDouble(Medicao::tempoMs).toArray()));
            }
        }
        List<Resumo> res = new ArrayList<>();
        for (List<Medicao> g : grupos.values()) {
            Medicao m0 = g.get(0);
            double[] t = g.stream().mapToDouble(Medicao::tempoMs).toArray();
            double[] k = g.stream().mapToDouble(Medicao::kernelMs).toArray();
            double mt = media(t);
            double sp = serial.containsKey(m0.arquivo()) ? serial.get(m0.arquivo()) / mt : Double.NaN;
            res.add(new Resumo(m0.arquivo(), m0.bytes(), m0.metodo(), m0.config(), t.length, mt, desvio(t),
                    Arrays.stream(t).min().orElse(Double.NaN), Arrays.stream(t).max().orElse(Double.NaN),
                    media(k), m0.ocorrencias(), sp));
        }
        return res;
    }

    static double media(double[] v) {
        double s = 0;
        for (double d : v) {
            s += d;
        }
        return v.length == 0 ? Double.NaN : s / v.length;
    }

    // desvio padrão amostral (n-1)
    static double desvio(double[] v) {
        if (v.length < 2) {
            return 0;
        }
        double m = media(v);
        double s = 0;
        for (double d : v) {
            s += (d - m) * (d - m);
        }
        return Math.sqrt(s / (v.length - 1));
    }

    private static String num(double d) {
        return Double.isNaN(d) ? "" : String.format(Locale.ROOT, "%.4f", d);
    }

    private static void gravarCsvMedicoes(List<Medicao> med, Path destino) throws IOException {
        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(destino, StandardCharsets.UTF_8))) {
            w.println("arquivo,tamanho_bytes,palavra,metodo,configuracao,amostra,ocorrencias,tempo_ms,kernel_ms");
            for (Medicao m : med) {
                w.println(String.join(",", m.arquivo(), String.valueOf(m.bytes()), m.palavra(), m.metodo(),
                        m.config(), String.valueOf(m.amostra()), String.valueOf(m.ocorrencias()),
                        num(m.tempoMs()), num(m.kernelMs())));
            }
        }
    }

    private static void gravarCsvResumo(List<Resumo> rs, Path destino) throws IOException {
        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(destino, StandardCharsets.UTF_8))) {
            w.println("arquivo,tamanho_bytes,metodo,configuracao,amostras,media_ms,desvio_ms,min_ms,max_ms,"
                    + "kernel_medio_ms,ocorrencias,speedup_vs_serial");
            for (Resumo r : rs) {
                w.println(String.join(",", r.arquivo(), String.valueOf(r.bytes()), r.metodo(), r.config(),
                        String.valueOf(r.n()), num(r.media()), num(r.desvio()), num(r.min()), num(r.max()),
                        num(r.kernelMedia()), String.valueOf(r.ocorrencias()), num(r.speedup())));
            }
        }
    }

    private static Resumo achar(List<Resumo> rs, String arq, String metodo, String cfg) {
        for (Resumo r : rs) {
            if (r.arquivo().equals(arq) && r.metodo().equals(metodo) && r.config().equals(cfg)) {
                return r;
            }
        }
        return null;
    }

    // O gráfico da GPU só é criado se houver dados reais de GPU.
    private static Map<String, Grafico> criarGraficos(List<Resumo> rs, int nucleos, List<Integer> threads,
                                                      List<Integer> locais, int localPadrao, boolean temGpu) {
        Map<String, Long> arquivos = new LinkedHashMap<>();
        for (Resumo r : rs) {
            arquivos.putIfAbsent(r.arquivo(), r.bytes());
        }
        List<String> cats = new ArrayList<>();
        for (var e : arquivos.entrySet()) {
            cats.add(e.getKey() + "\n(" + tamanho(e.getValue()) + ")");
        }
        Map<String, Grafico> out = new LinkedHashMap<>();

        List<Grafico.Serie> s1 = new ArrayList<>();
        s1.add(serie("SerialCPU", arquivos, rs, "SerialCPU", "-", false));
        s1.add(serie("ParallelCPU (" + nucleos + " threads)", arquivos, rs, "ParallelCPU", "threads=" + nucleos, false));
        if (temGpu) {
            s1.add(serie("ParallelGPU total (local=" + localPadrao + ")", arquivos, rs, "ParallelGPU", "local=" + localPadrao, false));
            s1.add(serie("ParallelGPU só kernel", arquivos, rs, "ParallelGPU", "local=" + localPadrao, true));
        }
        out.put("01_tempo_por_arquivo.png", new Grafico("Tempo médio por arquivo", "Arquivo de entrada",
                "Tempo (ms) - escala log", cats, s1, false, true));

        List<String> catT = new ArrayList<>();
        for (int t : threads) {
            catT.add(String.valueOf(t));
        }
        List<Grafico.Serie> s2 = new ArrayList<>();
        for (String arq : arquivos.keySet()) {
            double[] v = new double[threads.size()];
            for (int i = 0; i < v.length; i++) {
                Resumo r = achar(rs, arq, "ParallelCPU", "threads=" + threads.get(i));
                v[i] = r == null ? Double.NaN : r.speedup();
            }
            s2.add(new Grafico.Serie(arq, v, null));
        }
        out.put("02_speedup_threads.png", new Grafico("Speedup da CPU paralela vs serial", "Número de threads",
                "Speedup (x)", catT, s2, true, false));

        if (temGpu) {
            List<String> catL = new ArrayList<>();
            for (int l : locais) {
                catL.add(String.valueOf(l));
            }
            List<Grafico.Serie> s3 = new ArrayList<>();
            for (String arq : arquivos.keySet()) {
                double[] v = new double[locais.size()];
                for (int i = 0; i < v.length; i++) {
                    Resumo r = achar(rs, arq, "ParallelGPU", "local=" + locais.get(i));
                    v[i] = r == null ? Double.NaN : r.media();
                }
                s3.add(new Grafico.Serie(arq, v, null));
            }
            out.put("03_gpu_local_size.png", new Grafico("GPU: tempo x tamanho do work-group", "Local work size",
                    "Tempo (ms) - escala log", catL, s3, true, true));
        }
        return out;
    }

    private static Grafico.Serie serie(String nome, Map<String, Long> arquivos, List<Resumo> rs,
                                       String metodo, String cfg, boolean kernel) {
        double[] v = new double[arquivos.size()];
        double[] e = new double[arquivos.size()];
        int i = 0;
        for (String arq : arquivos.keySet()) {
            Resumo r = achar(rs, arq, metodo, cfg);
            v[i] = r == null ? Double.NaN : (kernel ? r.kernelMedia() : r.media());
            e[i] = (r == null || kernel) ? 0 : r.desvio();
            i++;
        }
        return new Grafico.Serie(nome, v, e);
    }

    static String tamanho(long bytes) {
        if (bytes < (1L << 20)) {
            return String.format(Locale.ROOT, "%.0f KB", bytes / 1024.0);
        }
        return String.format(Locale.ROOT, "%.1f MB", bytes / 1048576.0);
    }

    private static void gravarMarkdown(List<Resumo> rs, Path destino, String palavra, int amostras, int nucleos,
                                       String gpuNome, List<String> imagens, List<String> avisos) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("# Resultados gerados automaticamente\n\n## Ambiente de teste\n\n");
        sb.append("- Sistema: ").append(System.getProperty("os.name")).append(" ")
                .append(System.getProperty("os.arch")).append("\n");
        sb.append("- Java: ").append(System.getProperty("java.version")).append("\n");
        sb.append("- Núcleos lógicos da CPU: ").append(nucleos).append("\n");
        sb.append("- Memória máxima da JVM: ").append(Runtime.getRuntime().maxMemory() >> 20).append(" MB\n");
        sb.append("- GPU (OpenCL): ").append(gpuNome == null ? "não disponível nesta execução" : gpuNome).append("\n");
        sb.append("- Palavra buscada: `").append(palavra).append("`\n");
        sb.append("- Amostras por configuração: ").append(amostras).append(" (mais 1 execução de aquecimento descartada)\n\n");
        if (!avisos.isEmpty()) {
            sb.append("## Avisos\n\n");
            avisos.forEach(a -> sb.append("- ").append(a).append("\n"));
            sb.append("\n");
        }

        Map<String, List<Resumo>> porArq = new LinkedHashMap<>();
        for (Resumo r : rs) {
            porArq.computeIfAbsent(r.arquivo(), k -> new ArrayList<>()).add(r);
        }
        sb.append("## Tabelas (tempo em ms; média e desvio padrão)\n\n");
        for (var e : porArq.entrySet()) {
            sb.append("### ").append(e.getKey()).append(" (").append(tamanho(e.getValue().get(0).bytes())).append(")\n\n");
            sb.append("| Método | Configuração | Ocorrências | Média (ms) | Desvio (ms) | Mín (ms) | Máx (ms) | Kernel médio (ms) | Speedup vs serial |\n");
            sb.append("|---|---|---:|---:|---:|---:|---:|---:|---:|\n");
            for (Resumo r : e.getValue()) {
                sb.append(String.format(Locale.ROOT, "| %s | %s | %d | %.3f | %.3f | %.3f | %.3f | %s | %s |%n",
                        r.metodo(), r.config(), r.ocorrencias(), r.media(), r.desvio(), r.min(), r.max(),
                        Double.isNaN(r.kernelMedia()) ? "-" : String.format(Locale.ROOT, "%.3f", r.kernelMedia()),
                        Double.isNaN(r.speedup()) ? "-" : String.format(Locale.ROOT, "%.2fx", r.speedup())));
            }
            sb.append("\n");
        }
        sb.append("## Gráficos\n\n");
        for (String img : imagens) {
            sb.append("![").append(img).append("](graficos/").append(img).append(")\n\n");
        }
        Files.writeString(destino, sb.toString(), StandardCharsets.UTF_8);
    }
}
```

### Verificacao.java
```java
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

// Confere se Serial, CPU paralela e GPU contam igual em textos de borda
// (maiúsculas, pontuação, acentos, palavra no início/fim e cortada na fronteira dos blocos).
public final class Verificacao {

    private Verificacao() {
    }

    public static void executar() throws Exception {
        String[] palavras = {"de", "ação", "casa"};
        ParallelGPU gpu = null;
        try {
            gpu = new ParallelGPU();
            System.out.println("GPU: " + gpu.nome());
        } catch (Throwable e) {
            System.out.println("GPU indisponível (" + e + "): verificando apenas CPU.");
        }
        int casos = 0;
        int falhasSerial = 0;
        int falhasCpu = 0;
        int falhasGpu = 0;
        try {
            // o preenchimento varia de 0 a 600 bytes para cruzar várias fronteiras de bloco (256 e 512)
            for (int pad = 0; pad <= 600; pad++) {
                String s = "De, " + "a".repeat(pad) + " de. Ação! coração informação (casa) "
                        + "x".repeat(pad % 13) + " DE\nCasa,ação-de \"de\" desde dê de";
                for (String w : palavras) {
                    byte[] t = Texto.normalizar(s);
                    byte[] p = Texto.palavra(w);
                    long esperado = esperado(t, p);
                    casos++;
                    if (SerialCPU.executar(t, p).ocorrencias() != esperado) {
                        falhasSerial++;
                    }
                    for (int th : new int[] {2, 3, 8}) {
                        if (ParallelCPU.executar(t, p, th).ocorrencias() != esperado) {
                            falhasCpu++;
                        }
                    }
                    if (gpu != null) {
                        for (int l : gpu.locaisSuportados()) {
                            if (gpu.executar(t, p, l).ocorrencias() != esperado) {
                                falhasGpu++;
                            }
                        }
                    }
                }
            }
        } finally {
            if (gpu != null) {
                gpu.close();
            }
        }
        System.out.println("Casos de teste: " + casos);
        System.out.println("Falhas SerialCPU: " + falhasSerial + " | ParallelCPU: " + falhasCpu
                + " | ParallelGPU: " + (gpu == null ? "não testado" : String.valueOf(falhasGpu)));
        boolean ok = falhasSerial + falhasCpu + falhasGpu == 0;
        System.out.println(ok ? "VERIFICAÇÃO OK: todos os métodos contam igual." : "VERIFICAÇÃO FALHOU.");
    }

    // Referência independente do algoritmo testado: divide o texto normalizado por espaços.
    private static long esperado(byte[] t, byte[] p) {
        String palavra = new String(p, StandardCharsets.UTF_8);
        return Arrays.stream(new String(t, StandardCharsets.UTF_8).split(" +")).filter(palavra::equals).count();
    }
}
```

### Grafico.java
```java
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;

// Gráfico de barras ou linhas em Swing/Java2D; exibe em janela ou salva em PNG.
public class Grafico extends JPanel {

    public record Serie(String nome, double[] valores, double[] erros) {
    }

    private static final Color[] CORES = {
        new Color(0x1f77b4), new Color(0xff7f0e), new Color(0x2ca02c), new Color(0xd62728),
        new Color(0x9467bd), new Color(0x8c564b), new Color(0xe377c2), new Color(0x7f7f7f)
    };

    private final String titulo;
    private final String eixoX;
    private final String eixoY;
    private final List<String> categorias;
    private final List<Serie> series;
    private final boolean linhas;
    private final boolean escalaLog;

    public Grafico(String titulo, String eixoX, String eixoY, List<String> categorias,
                   List<Serie> series, boolean linhas, boolean escalaLog) {
        this.titulo = titulo;
        this.eixoX = eixoX;
        this.eixoY = eixoY;
        this.categorias = categorias;
        this.series = series;
        this.linhas = linhas;
        this.escalaLog = escalaLog;
        setBackground(Color.WHITE);
        setPreferredSize(new Dimension(1000, 600));
    }

    public String titulo() {
        return titulo;
    }

    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        final int W = getWidth();
        final int H = getHeight();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, W, H);

        Font base = new Font(Font.SANS_SERIF, Font.PLAIN, 13);
        g.setFont(base.deriveFont(Font.BOLD, 17f));
        FontMetrics fm = g.getFontMetrics();
        g.setColor(Color.BLACK);
        g.drawString(titulo, (W - fm.stringWidth(titulo)) / 2, 28);

        g.setFont(base);
        fm = g.getFontMetrics();
        int lx = 30;
        int ly = 52;
        for (int s = 0; s < series.size(); s++) {
            int larg = 22 + fm.stringWidth(series.get(s).nome()) + 20;
            if (lx + larg > W - 20) {
                lx = 30;
                ly += 20;
            }
            g.setColor(CORES[s % CORES.length]);
            g.fillRect(lx, ly - 11, 13, 13);
            g.setColor(Color.BLACK);
            g.drawString(series.get(s).nome(), lx + 19, ly);
            lx += larg;
        }

        final int x0 = 90;
        final int x1 = W - 30;
        final int y0 = ly + 22;
        final int y1 = H - 75;

        double max = 0;
        double minPos = Double.POSITIVE_INFINITY;
        for (Serie s : series) {
            for (int i = 0; i < s.valores().length; i++) {
                double v = s.valores()[i];
                if (Double.isNaN(v)) {
                    continue;
                }
                double e = (s.erros() != null && !Double.isNaN(s.erros()[i])) ? s.erros()[i] : 0;
                max = Math.max(max, v + e);
                if (v > 0) {
                    minPos = Math.min(minPos, v);
                }
            }
        }
        if (max <= 0) {
            max = 1;
        }
        if (Double.isInfinite(minPos)) {
            minPos = 1;
        }
        double lo;
        double hi;
        if (escalaLog) {
            lo = Math.pow(10, Math.floor(Math.log10(minPos)));
            hi = Math.pow(10, Math.ceil(Math.log10(max)));
            if (hi <= lo) {
                hi = lo * 10;
            }
        } else {
            lo = 0;
            hi = bonito(max * 1.05);
        }

        DecimalFormat fmt = new DecimalFormat("0.###", DecimalFormatSymbols.getInstance(Locale.ROOT));
        g.setStroke(new BasicStroke(1f));
        if (escalaLog) {
            for (double v = lo; v <= hi * 1.0001; v *= 10) {
                int y = mapY(v, lo, hi, y0, y1);
                grade(g, fm, fmt.format(v), x0, x1, y);
            }
        } else {
            for (int k = 0; k <= 5; k++) {
                double v = hi * k / 5.0;
                grade(g, fm, fmt.format(v), x0, x1, mapY(v, lo, hi, y0, y1));
            }
        }
        g.setColor(Color.BLACK);
        g.drawLine(x0, y0, x0, y1);
        g.drawLine(x0, y1, x1, y1);

        g.drawString(eixoX, (x0 + x1) / 2 - fm.stringWidth(eixoX) / 2, H - 12);
        Graphics2D gr = (Graphics2D) g.create();
        gr.rotate(-Math.PI / 2);
        gr.drawString(eixoY, -((y0 + y1) / 2 + fm.stringWidth(eixoY) / 2), 22);
        gr.dispose();

        int nc = Math.max(1, categorias.size());
        double gw = (x1 - x0) / (double) nc;
        int ns = Math.max(1, series.size());

        for (int c = 0; c < categorias.size(); c++) {
            int cx = (int) (x0 + gw * (c + 0.5));
            String[] partes = categorias.get(c).split("\n");
            for (int p = 0; p < partes.length; p++) {
                g.drawString(partes[p], cx - fm.stringWidth(partes[p]) / 2, y1 + 18 + 16 * p);
            }
        }

        for (int s = 0; s < series.size(); s++) {
            Serie se = series.get(s);
            Color cor = CORES[s % CORES.length];
            if (linhas) {
                g.setStroke(new BasicStroke(2.5f));
                int px = -1;
                int py = -1;
                for (int c = 0; c < se.valores().length; c++) {
                    double v = se.valores()[c];
                    if (Double.isNaN(v)) {
                        px = -1;
                        continue;
                    }
                    int x = (int) (x0 + gw * (c + 0.5));
                    int y = mapY(v, lo, hi, y0, y1);
                    g.setColor(cor);
                    if (px >= 0) {
                        g.drawLine(px, py, x, y);
                    }
                    g.fillOval(x - 5, y - 5, 10, 10);
                    px = x;
                    py = y;
                }
            } else {
                double bw = gw * 0.8 / ns;
                for (int c = 0; c < se.valores().length; c++) {
                    double v = se.valores()[c];
                    if (Double.isNaN(v)) {
                        continue;
                    }
                    double bx = x0 + gw * c + gw * 0.1 + bw * s;
                    int y = mapY(v, lo, hi, y0, y1);
                    g.setColor(cor);
                    g.fillRect((int) bx, y, Math.max(1, (int) bw - 1), y1 - y);
                    double e = (se.erros() != null) ? se.erros()[c] : 0;
                    if (!Double.isNaN(e) && e > 0) {
                        int ya = mapY(v + e, lo, hi, y0, y1);
                        int yb = mapY(Math.max(v - e, lo), lo, hi, y0, y1);
                        int xm = (int) (bx + bw / 2);
                        g.setColor(Color.BLACK);
                        g.setStroke(new BasicStroke(1.2f));
                        g.drawLine(xm, ya, xm, yb);
                        g.drawLine(xm - 3, ya, xm + 3, ya);
                        g.drawLine(xm - 3, yb, xm + 3, yb);
                    }
                }
            }
        }
        g.dispose();
    }

    private static void grade(Graphics2D g, FontMetrics fm, String rotulo, int x0, int x1, int y) {
        g.setColor(new Color(0xdddddd));
        g.drawLine(x0, y, x1, y);
        g.setColor(Color.BLACK);
        g.drawString(rotulo, x0 - 8 - fm.stringWidth(rotulo), y + 5);
    }

    private int mapY(double v, double lo, double hi, int y0, int y1) {
        double f;
        if (escalaLog) {
            v = Math.max(v, lo);
            f = (Math.log10(v) - Math.log10(lo)) / (Math.log10(hi) - Math.log10(lo));
        } else {
            f = (v - lo) / (hi - lo);
        }
        f = Math.max(0, Math.min(1, f));
        return (int) Math.round(y1 - f * (y1 - y0));
    }

    private static double bonito(double v) {
        double exp = Math.pow(10, Math.floor(Math.log10(v)));
        double f = v / exp;
        double n = f <= 1 ? 1 : f <= 2 ? 2 : f <= 5 ? 5 : 10;
        return n * exp;
    }

    public void salvarPng(Path destino, int largura, int altura) throws IOException {
        setSize(largura, altura);
        BufferedImage img = new BufferedImage(largura, altura, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        paint(g);
        g.dispose();
        ImageIO.write(img, "png", destino.toFile());
    }

    public static void mostrarJanela(List<Grafico> graficos) {
        SwingUtilities.invokeLater(() -> {
            JFrame f = new JFrame("Contagem de palavras - Serial x CPU paralela x GPU");
            JTabbedPane abas = new JTabbedPane();
            for (Grafico gr : graficos) {
                abas.addTab(gr.titulo(), gr);
            }
            f.add(abas);
            f.pack();
            f.setLocationRelativeTo(null);
            f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            f.setVisible(true);
        });
    }
}
```

### GeradorTexto.java
```java
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Random;

// Gera textos sintéticos reprodutíveis: "zipf" (palavras comuns frequentes) e "uniforme".
public final class GeradorTexto {

    private GeradorTexto() {
    }

    static final String[] VOCAB = {
        "de", "a", "o", "que", "e", "do", "da", "em", "um", "para", "é", "com", "não", "uma", "os", "no",
        "se", "na", "por", "mais", "as", "dos", "como", "mas", "foi", "ao", "ele", "das", "tem", "seu",
        "sua", "ou", "ser", "quando", "muito", "nos", "já", "está", "eu", "também", "só", "pelo", "pela",
        "até", "isso", "ela", "entre", "era", "depois", "sem", "mesmo", "aos", "ter", "seus", "quem",
        "nas", "me", "esse", "eles", "você", "foram", "essa", "nem", "suas", "meu", "minha", "têm",
        "tempo", "dados", "texto", "palavra", "busca", "sistema", "programa", "processamento", "paralelo",
        "algoritmo", "memória", "desempenho", "execução", "arquivo", "contagem", "resultado", "análise",
        "linguagem", "núcleo", "eficiência", "aplicação", "pesquisa", "tecnologia", "informação", "rede",
        "cidade", "pessoa", "trabalho", "história", "mundo", "vida", "casa", "país", "governo", "escola",
        "livro", "água", "ação", "paixão", "coração", "são", "ninguém", "além", "então", "porque",
        "problema", "forma", "parte", "caso", "ano", "dia", "vez", "lugar", "momento", "grupo"
    };

    public static void gerarPadrao(Path pasta) throws IOException {
        Files.createDirectories(pasta);
        System.out.println("Gerando textos de teste em " + pasta.toAbsolutePath() + " ...");
        gerar(pasta.resolve("zipf_100KB.txt"), 100L << 10, true, 1);
        gerar(pasta.resolve("zipf_1MB.txt"), 1L << 20, true, 2);
        gerar(pasta.resolve("zipf_10MB.txt"), 10L << 20, true, 3);
        gerar(pasta.resolve("zipf_50MB.txt"), 50L << 20, true, 4);
        gerar(pasta.resolve("uniforme_10MB.txt"), 10L << 20, false, 5);
    }

    public static void gerar(Path destino, long bytes, boolean zipf, long semente) throws IOException {
        Random rnd = new Random(semente);
        double[] acum = new double[VOCAB.length];
        double soma = 0;
        for (int i = 0; i < VOCAB.length; i++) {
            soma += zipf ? 1.0 / (i + 1) : 1.0;
            acum[i] = soma;
        }
        long escritos = 0;
        StringBuilder sb = new StringBuilder();
        try (Writer w = new BufferedWriter(new OutputStreamWriter(Files.newOutputStream(destino),
                StandardCharsets.UTF_8), 1 << 16)) {
            while (escritos < bytes) {
                sb.setLength(0);
                int nPal = 8 + rnd.nextInt(13);
                for (int i = 0; i < nPal; i++) {
                    int idx = Arrays.binarySearch(acum, rnd.nextDouble() * soma);
                    if (idx < 0) {
                        idx = -idx - 1;
                    }
                    String pal = VOCAB[Math.min(idx, VOCAB.length - 1)];
                    if (i == 0) {
                        pal = Character.toUpperCase(pal.charAt(0)) + pal.substring(1);
                    }
                    sb.append(pal);
                    if (i == nPal - 1) {
                        sb.append(rnd.nextInt(4) == 0 ? ".\n" : ". ");
                    } else {
                        sb.append(rnd.nextInt(12) == 0 ? ", " : " ");
                    }
                }
                String s = sb.toString();
                w.write(s);
                escritos += s.getBytes(StandardCharsets.UTF_8).length;
            }
        }
    }
}
```

### Main.java
```java
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class Main {

    public static void main(String[] argv) {
        try {
            executar(argv);
        } catch (NoSuchFileException e) {
            erro("Arquivo ou pasta não encontrado: " + e.getFile());
        } catch (IllegalArgumentException | IOException e) {
            erro(e.getMessage());
        } catch (Exception e) {
            erro("Falha inesperada: " + e);
        }
    }

    private static void erro(String msg) {
        System.err.println("Erro: " + msg);
        System.exit(1);
    }

    private static void executar(String[] argv) throws Exception {
        List<String> a = new ArrayList<>(Arrays.asList(argv));
        boolean janela = a.remove("--janela");
        if (!janela) {
            System.setProperty("java.awt.headless", "true");
        }
        if (a.isEmpty()) {
            uso();
            return;
        }
        switch (a.get(0)) {
            case "gerar" -> GeradorTexto.gerarPadrao(Path.of(opt(a, 1, "dados")));
            case "verificar" -> Verificacao.executar();
            case "contar" -> contar(a);
            case "benchmark" -> Benchmark.executar(Path.of(opt(a, 1, "dados")), Path.of("resultados"),
                    opt(a, 2, "a"), inteiro(opt(a, 3, "5"), "amostras", 3), janela);
            default -> uso();
        }
    }

    private static String opt(List<String> a, int i, String padrao) {
        return a.size() > i ? a.get(i) : padrao;
    }

    private static int inteiro(String valor, String nome, int minimo) {
        try {
            int v = Integer.parseInt(valor.trim());
            if (v >= minimo) {
                return v;
            }
        } catch (NumberFormatException e) {
            // cai na mensagem abaixo
        }
        throw new IllegalArgumentException("O valor de '" + nome + "' deve ser um inteiro >= " + minimo
                + " (recebido: '" + valor + "').");
    }

    private static void contar(List<String> a) throws Exception {
        if (a.size() < 3) {
            uso();
            return;
        }
        Path arquivo = Path.of(a.get(1));
        if (!Files.isRegularFile(arquivo)) {
            throw new IllegalArgumentException("Arquivo não encontrado: " + arquivo);
        }
        int threads = a.size() > 3 ? inteiro(a.get(3), "threads", 1) : Runtime.getRuntime().availableProcessors();
        byte[] t = Texto.carregar(arquivo);
        byte[] p = Texto.palavra(a.get(2));

        SerialCPU.executar(t, p); // aquecimento
        imprimir("SerialCPU", SerialCPU.executar(t, p));
        ParallelCPU.executar(t, p, threads);
        imprimir("ParallelCPU", ParallelCPU.executar(t, p, threads));

        try (ParallelGPU gpu = new ParallelGPU()) {
            int l = gpu.localPadrao();
            gpu.executar(t, p, l); // aquecimento
            imprimir("ParallelGPU", gpu.executar(t, p, l));
        } catch (Throwable e) {
            System.out.println("ParallelGPU: indisponível (" + e + ")");
        }
    }

    private static void imprimir(String nome, Resultado r) {
        System.out.printf(Locale.ROOT, "%s: %d ocorrências em %.2f ms%n", nome, r.ocorrencias(), r.tempoMs());
    }

    private static void uso() {
        System.out.println("""
                Uso:
                  Main gerar [pasta=dados]
                  Main verificar
                  Main contar <arquivo.txt> <palavra> [threads]
                  Main benchmark [pasta=dados] [palavra=a] [amostras=5, mínimo 3] [--janela]
                (veja build.sh/run.sh ou build.bat/run.bat)""");
    }
}
```

### Resultado.java
```java
public record Resultado(long ocorrencias, double tempoMs, double kernelMs) {
}
```