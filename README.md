# Lib — app Android para estudar Libras

> Nome visível: **Lib**. O `applicationId` real continua `br.com.estudos.app` (trocar quebraria a atualização por cima de uma instalação existente).
> O nome "Estudos" aparece abaixo só no histórico das versões antigas.

## Versão 0.8.0 (etapa 3: extras locais)
Tudo roda no aparelho, sem rede, sem permissões novas e **sem migração de banco** (só consultas novas).
- **Favoritos:** tela com sinais, textos e vídeos favoritos (Teoria e Gramática). *Remover* tira só a marca; o conteúdo fica.
- **Revisar agora:** lista os sinais que precisam de revisão, cada um com o motivo (errou nos últimos 14 dias; aprendido sem prática há mais de 6 meses).
  *Praticar estes sinais* abre a prática só com eles; as alternativas erradas vêm de todos os sinais com mídia.
- **Sinal do dia:** cartão na tela inicial. Prefere um sinal da fila de revisão e muda uma vez por dia. Botões *Ver sinal* e *Praticar*.
- **Busca geral offline:** sinais (nome, contexto, significados, definições, exemplos), textos de Teoria e Gramática, vídeos,
  exercícios e questões. Todas as palavras precisam aparecer; ignora acentos e maiúsculas. Filtro por tipo.
- **Histórico:** resumo geral, por área e dos últimos 7 dias (só aparece com 3 práticas em 2 dias diferentes) e lista das práticas recentes.
  *Limpar histórico* pede confirmação e não mexe nos sinais nem no nível de cada sinal.
- Código novo: `domain/extras/Extras.kt` (regras puras, com `ExtrasTest`), `data/ExtrasRepository.kt`, `ui/extras/*`.

## Versão 0.7.0 (etapa 2)
- **Exercícios:** agora dá para criar e editar questões dentro do app (pergunta, alternativa correta, incorretas, dicas),
  reordenar e excluir questões (com confirmação) e reordenar as mídias de cada questão (↑ ↓).
  Fotos e vídeos são adicionados no cartão da questão depois de salvar.
- **Quadro espacial da Gramática:** já existia (referentes arrastáveis, zona-alvo desenhada com o dedo, 6 relações,
  validação de questão completa). Nada mudou aqui.
- **Reordenação:** botões ↑ ↓ existem em sinais, mídias, componentes, significados, pastas, exercícios, questões e materiais;
  o arraste (segurar e arrastar) existe na resposta da prática de Gramática.

## Versão 0.6.0 (etapa 1 da evolução para o Lib)
- **Editor de sinais:** botões *Perguntar ao chat* (copia o pedido com o nome do sinal) e *Adicionar resposta do chat*
  (lê a área de transferência e mostra uma prévia). Nada muda antes de você tocar em *Aplicar*.
- **Prática de sinais compostos:** o sinal composto mostra 4 combinações de componentes (uma certa).
  Sem material para 3 combinações erradas, a pergunta usa as alternativas comuns e o app avisa.
- **Histórico de práticas:** cada prática concluída (sinais, exercícios, gramática) grava data, total e acertos
  na tabela `practice_sessions` (já existia no banco; nenhuma migração nova).
- **Favoritos de sinais:** botão *Favoritar* no detalhe do sinal. A tela inicial lista os favoritos.
- **Correções de build:** `LibHomeScreen`/`LibHomeViewModel` criados, `TransferScreen` ligado ao `HomeViewModel`
  e `ExerciseScreen` com material de apoio.



Kotlin + Jetpack Compose + Room. Funciona 100% offline. Interface em português do Brasil.

## Como compilar e rodar
1. Instale o **Android Studio** (versão atual) — ele já traz o JDK 17+ necessário.
2. `File > Open` e escolha a pasta `Estudos`. Aguarde o *Gradle Sync* (precisa de internet na primeira vez).
   - O arquivo `gradle-wrapper.jar` (binário) não vem no zip; o Android Studio baixa o Gradle 8.10.2 sozinho
     a partir de `gradle/wrapper/gradle-wrapper.properties`. Para usar `./gradlew` no terminal, rode uma vez `gradle wrapper`.
   - Se o Studio sugerir atualizar o Android Gradle Plugin, pode aceitar.
3. Escolha um emulador ou celular (Android 8.0+, API 26) e clique em **Run**.
4. Testes unitários do parser: `./gradlew :app:testDebugUnitTest` (ou botão direito em `TxtParserTest > Run`).

Requisitos: minSdk 26, compileSdk/targetSdk 35, Kotlin 2.0.21, AGP 8.7.3, Room 2.6.1, Compose BOM 2024.10.01
(todas as versões ficam em `gradle/libs.versions.toml`).

## Gerar o app no Codemagic
1. Suba **o conteúdo da pasta `Estudos`** (não a pasta em si) para a raiz de um repositório Git (GitHub/GitLab/Bitbucket).
   O `codemagic.yaml` precisa ficar na raiz, ao lado de `settings.gradle.kts`.
   O build usa a máquina `mac_mini_m2` (disponível no plano gratuito; já traz o Android SDK).
2. No Codemagic: *Add application* > escolha o repositório > tipo de projeto **Android** > selecione a configuração
   **`codemagic.yaml`**.
3. **APK instalável, sem configurar nada:** inicie o workflow **`android-debug`** (*Start new build*). Ao final, baixe
   o `.apk` em *Artifacts* e instale no celular (permita "instalar apps desconhecidos").
   Esse workflow também roda sozinho a cada push em `main`/`master`.
4. **APK + AAB assinados (`android-release`):** primeiro cadastre um keystore em *Teams > Code signing identities >
   Android keystores* com o nome de referência `estudos_keystore` (como criar o keystore está comentado no `codemagic.yaml`).
   Dispare manualmente ou criando uma tag `v*` (ex.: `v0.2.0`).
5. O `gradle-wrapper.jar` é gerado automaticamente durante o build (passo "Preparar o Gradle Wrapper"), e o
   `versionCode` usa o `BUILD_NUMBER` do Codemagic.

## Novidades da versão 0.3.0
- **Fotos e vídeos nos exercícios**: botão "Adicionar foto/vídeo" em cada questão (várias de uma vez). Os arquivos ficam no armazenamento
  privado do app (`files/media/<exercício>/`), copiados em fluxo, **sem limite de quantidade ou tamanho além do espaço livre do aparelho**;
  o banco (Room/SQLite) guarda só os metadados e o vínculo com a questão (migração 1→2 automática, sem perder dados).
- **Código [EX] no TXT**, logo antes de `[Pergunta]`, liga a questão às mídias `E1.jpg`, `E2.mp4`, `E2_2.png`...
- **Exportar/Importar ZIP** (menu ⋮ da tela inicial). Estrutura:
  ```
  Curso/
    Exercício A.txt
    Pasta 1/
      Exercício B.txt
      media/Exercício B/E1.jpg, E2.mp4
    media/Exercício A/E1.jpg
  ```
  Toda pasta (inclusive a do curso) tem a subpasta `media`, com uma pasta por exercício. Cada pasta de primeiro nível do ZIP é um curso.
- **Praticar**: uma questão por vez, barra de progresso dividida por questão (verde = acertou, vermelha = errou), resultado final com
  "Refazer todos" e "Refazer só os que errei". Embaralhar questões/alternativas é configurável por exercício.

## O que estava implementado antes
**Etapa 1** — navegação; banco local Room (IDs UUID estáveis, esquema exportado em `app/schemas`);
cursos, pastas e subpastas em vários níveis; criar/editar/excluir (com confirmação que lista o que será removido);
subir/descer na lista; mover pastas e exercícios entre pastas **do mesmo curso**; capa opcional
(copiada para o armazenamento privado do app, reduzida a 1024 px; sem imagem não aparece quadro vazio).

**Etapa 2** — importação de exercício a partir de **um** TXT (todas as questões = um exercício);
nome inicial = nome do arquivo sem `.txt`; leitura UTF-8 (com/sem BOM), UTF-16 com BOM ou Windows-1252; CRLF/LF/CR;
validação com linha e causa de cada problema; prévia com opção de cancelar; importação transacional (tudo ou nada);
tela do exercício (renomear, capa, excluir, lista das questões importadas); tela de **Ajuda** com o formato e exemplo copiável.

## Formato do TXT
```
[Pergunta] Enunciado
[correta] Alternativa correta
[1errada] Alternativa incorreta
[2errada] Outra incorreta
[1dica] Primeira dica
[2dica] Segunda dica
```
Marcador e texto na mesma linha; maiúsculas/minúsculas não importam; linhas em branco são ignoradas; numeração não precisa ser contínua.
Cada questão exige 1 `[correta]` e ao menos 1 `[Nerrada]`. Linha sem marcador, marcador desconhecido, `[correta]` repetido
ou questão incompleta = **erro** (a questão não é importada, mas as demais sim, com aviso na prévia).
Numeração repetida = **aviso** (as duas entradas são mantidas). Limite do arquivo: 2 MB.

## Ainda NÃO implementado
Vídeos do YouTube, backup completo/Google Drive e o histórico de tentativas (o andamento de uma prática fica só na memória:
se o app for fechado, recomeça). Capas de curso/pasta/exercício não vão no ZIP.

## Limitações conhecidas desta versão
- Mover itens só funciona dentro do mesmo curso.
- Subpastas aparecem antes dos exercícios; a ordem é ajustada dentro de cada grupo.
- Editar o texto das questões de um exercício já importado ainda não existe (reimporte o TXT corrigido); as mídias podem ser adicionadas/removidas no app.
- A ordem de cursos/pastas/exercícios dentro do ZIP importado é alfabética (a ordem manual não é guardada no ZIP).
- Diálogos de edição fecham ao girar a tela (os dados salvos não são afetados).
- `allowBackup=false`: o backup automático do Android fica desligado de propósito; o backup próprio vem na Etapa 5.


## Versão 0.4.0 — Sinais de Libras
- **Pasta de sinais**: em um curso/pasta, *Adicionar > Nova pasta de sinais (Libras)*. Abaixo do cartão da pasta aparece **Praticar sinais**.
- **Cadastro de sinal** (tela cheia): várias fotos e/ou vídeos; sinal simples ou composto (lista independente com rolagem própria e
  barra de pesquisa fixa no topo); nome; contexto (com sugestões dos contextos já usados).
- **Lista**: em cascata, compacta (miniatura, nome, contexto, tipo, barra de nível e situação). Organização por contexto, ordem alfabética,
  ordem de aprendizado ou simples/compostos (menu *Organizar*, guardada por pasta).
- **Pesquisa**: mostra os sinais que mais combinam, com mídia grande, nome embaixo à esquerda, classificações ao lado e setas ‹ › para trocar a mídia.
- **Aprendido × não aprendido**: sinal novo conta como *não aprendido*. Passa a aprendido ao ser acertado de primeira numa prática (sinal novo) ou manualmente.
  Aprendido e sem prática por 180 dias = "não vejo há um tempo".
- **Barra de nível**: acertos de primeira nos últimos 30 dias ÷ 10 (máx. 100%). Sem praticar, diminui sozinha.
- **Prática**: 3 barras (já aprendi / novos / há tempo sem ver), máx. 50 cada e limitadas ao que existe (sem sinais = barra cinza e sem arrastar).
  Modos *sinal → nome*, *nome → sinal* e *mesclado*; 4 opções com preferência por sinais aprendidos; opção errada fica cinza e as demais continuam clicáveis.
- Banco de dados: versão 3, com migração automática a partir da 2 (nenhum dado é apagado). Fotos/vídeos dos sinais ficam em `filesDir/media/<id do sinal>/`.
- **Limitação**: pastas de sinais ainda não entram no ZIP de exportação (o app avisa na exportação). Excluí-las apaga também os arquivos de mídia.
- Testes: `SignLogicTest` cobre busca, organização, categorias, nível e sorteio da prática.

## Versão 0.4.1 — correção do Codemagic
- O passo "Preparar o Gradle Wrapper" falhava com *"Directory ... does not contain a Gradle build"* (o Gradle 8.14 da máquina não roda
  `gradle wrapper` numa pasta sem `settings.gradle`). Agora o wrapper é gerado numa pasta temporária com um `settings.gradle` vazio e,
  se ainda assim falhar, o `gradlew` passa a chamar o Gradle instalado na máquina, em vez de interromper o build.

## Versão 0.5.0 — Sinais v2 e Gramática da Libras
**Banco de dados: versão 4** (migração automática 3→4; as migrações 1→2 e 2→3 continuam). Nada é apagado na atualização.

### Sinais (atualização)
- **Significados**: cada sinal tem vários significados (nome curto, definição, exemplos, observações) e **classificações gramaticais por significado**
  com os códigos 0–11 do formato (Outro, Substantivo, Verbo, Adjetivo, Advérbio, Pronome, Numeral, Articulador de pergunta, Conjunção,
  Preposição, Interjeição, Classificador). Também há observações gerais do sinal.
- **Composição**: componentes ordenáveis, de **qualquer pasta** (sinais homônimos aparecem com pasta e significado), referenciados por **ID interno**.
  O app impede ciclos (inclusive indiretos) ao salvar e ao escolher componentes; exige ≥ 1 componente; ao excluir um sinal usado em composições
  mostra quais são antes de confirmar e o retira delas.
- **Tela do sinal** (detalhe): mídia, composição (toque no componente para ver a mídia dele; só um toca por vez), significados, classes, observações e "usado em".
- **Lista**: filtros por classe, simples/composto, com fotos/vídeos/significados; busca também em significados, definições e exemplos.
- **Nomes de mídia** no padrão `nomedosinal` + `ft`/`vd` + `med` + número (ex.: `paidamaeftmed1.jpg`, `paidamaevdmed1.mp4`), numerações independentes e
  sem lacunas, recalculadas ao reordenar/remover/renomear. Decisão de segurança: no aparelho cada arquivo mantém um **nome interno fixo** e a ligação
  com o sinal é por ID; os nomes do padrão são os da tela do sinal e da **exportação**.
- **TXT de sinais versão 2** (`[TIPO_ARQUIVO] SINAIS_LIBRAS`, `[VERSAO_FORMATO] 2`): blocos `[1sinal] [1media] [1simples] [1composto] [1classificação] [1significados]`
  + `[1m.nome] [1m.def] [1m.ex] [1m.cl] [1m.obs] [1id] [1composto_ids] [1contexto] [1aprendido] [1observacoes] [1pasta]`. Texto livre usa escape de uma linha
  (`\n`, `\\`, `\;` em listas). Arquivos antigos (só os 6 primeiros marcadores, sem cabeçalho) continuam sendo lidos.
- **Importar TXT** (menu *Arquivos* da pasta): prévia com rejeitados, componentes não encontrados e duplicados (por ID e por nome), e escolha por duplicado:
  importar como novo, ignorar, mesclar ou substituir (substituir exige confirmação). A importação é uma transação única. TXT não traz mídia (use o ZIP).

### Gramática da Libras
- Nova **pasta de gramática** (*Adicionar > Nova pasta de gramática*), com dois modos independentes: **básico** e **espacial**.
- Cada modo: **material de estudo** (título, texto, link, vídeo — abertos fora do app, com validação de URL), **exercícios-base** por dificuldade
  (Fácil/Médio/Difícil, embaralhar, quantidade-alvo que cria rascunhos) e **prática**.
- **Questões**: frase em português, peças (com categoria e distratoras), respostas aceitas (principal + alternativas), dicas, explicação e observação do responsável.
  Peças comparadas **por ID** (peças com o mesmo texto não se confundem). No modo espacial: referentes arrastáveis, zonas-alvo desenhadas, relações
  (esquerda/direita/acima/abaixo/perto/longe) ou disposição livre. Questões incompletas ficam como **rascunho** e nunca entram na prática.
- **Prática**: um exercício-base ou **treino misto** (sliders por dificuldade limitados ao que existe), uma questão por vez, barra segmentada
  verde/vermelha, tentar de novo opcional (o erro continua registrado), resultado com **refazer tudo** ou **só os erros**. Montagem da resposta por toque,
  reordenação segurando e arrastando (com botões ↑ ↓ como alternativa).
- **TXT de gramática** (`[TIPO_ARQUIVO] GRAMATICA_LIBRAS`) com blocos `[INICIO_MODO]`, `[INICIO_MATERIAL]`, `[INICIO_EXERCICIO]`, `[INICIO_QUESTAO]`, `[INICIO_PECA]`,
  `[INICIO_REFERENTE]`, `[INICIO_RELACAO]`; escopo PASTA (os dois modos) ou MODO. Importação com política: adicionar como novo, mesclar (pula IDs existentes) ou substituir (com confirmação).

### ZIP completo
- Agora leva **sinais** (`<pasta>/sinais.txt` + `<pasta>/midias/<sinal [id]>/<nome no padrão>`) e **gramática** (`<pasta>/__gramatica__/gramatica.txt`) junto de exercícios e mídias.
- `manifesto.json` na raiz: versão do esquema, contagens e **tamanho + SHA-256** de cada mídia. Na importação, backup de versão mais nova que o app é bloqueado;
  mídia com tamanho diferente é ignorada com aviso; mídia de sinal também tem o SHA-256 conferido na cópia.
- Importar um ZIP cria cursos novos com identificadores novos (nunca altera o que existe). Opção explícita **"Substituir cursos existentes com o mesmo nome"**:
  só depois da importação nova dar certo, os cursos antigos de mesmo nome são apagados (com aviso e confirmação).

### Limitações conhecidas
- Não compilado/testado em dispositivo por quem escreveu esta versão: rode `:app:testDebugUnitTest` e teste a migração 3→4 num aparelho com dados da 0.4.x.
- Não há teste instrumentado de migração (precisa de aparelho/emulador e dos esquemas exportados em `app/schemas`).
- Reordenar peças arrastando exige **segurar** a peça; os botões ↑ ↓ funcionam sempre.
- TXT de sinais não carrega mídia; fotos/vídeos de sinais só viajam no ZIP.
- O andamento de uma prática (sinais ou gramática) fica só na memória.
