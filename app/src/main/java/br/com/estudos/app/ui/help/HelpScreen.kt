@file:OptIn(ExperimentalMaterial3Api::class)

package br.com.estudos.app.ui.help

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

private val EXAMPLE = """
[E1]
[Pergunta] Qual é o sinal apresentado?
[correta] Resposta correta
[1errada] Primeira alternativa incorreta
[2errada] Segunda alternativa incorreta
[1dica] Observe a posição das mãos.
[2dica] Preste atenção também ao movimento.

[E2]
[Pergunta] Qual alternativa descreve melhor o sinal?
[correta] Descrição correta
[1errada] Outra resposta
[1dica] Repare na expressão facial.
""".trimIndent()

@Composable
fun HelpScreen(onBack: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ajuda e formato do TXT") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Como organizar o conteúdo", style = MaterialTheme.typography.titleMedium)
            Text(
                "Um curso contém pastas e subpastas (em vários níveis). Cada pasta (ou o próprio curso) " +
                    "pode conter exercícios. Em cada item, o menu “⋮” permite editar nome e capa, mover, " +
                    "reordenar e excluir. Capas são opcionais."
            )

            Text("Como criar um exercício", style = MaterialTheme.typography.titleMedium)
            Text(
                "Prepare um arquivo .txt, abra a pasta desejada, toque em “Adicionar” e depois em " +
                    "“Importar exercício (arquivo TXT)”. Cada arquivo TXT vira UM exercício, com todas as " +
                    "questões que ele contém. O nome inicial é o nome do arquivo (sem “.txt”). " +
                    "O app mostra uma prévia e avisa sobre qualquer erro antes de importar."
            )

            Text("Marcadores (sempre na mesma linha do texto)", style = MaterialTheme.typography.titleMedium)
            Text(
                "[E1], [E2]… (opcional) vai logo ANTES do [Pergunta] e liga a questão às suas fotos/vídeos.\n" +
                    "[Pergunta] inicia uma nova questão e traz o enunciado.\n" +
                    "[correta] é a alternativa correta (exatamente uma por questão).\n" +
                    "[1errada], [2errada]… são as alternativas incorretas (pelo menos uma).\n" +
                    "[1dica], [2dica]… são as dicas, exibidas em ordem numérica (opcionais)."
            )
            Text(
                "Maiúsculas e minúsculas não importam, linhas em branco são ignoradas e os números não precisam " +
                    "ser contínuos. Marcadores repetidos geram um aviso. Linhas sem marcador, marcadores " +
                    "desconhecidos e questões incompletas são apontados com o número da linha, e essas questões " +
                    "não são importadas até você corrigir o arquivo. Salve em UTF-8 (arquivos ANSI também são aceitos)."
            )

            Text("Fotos e vídeos", style = MaterialTheme.typography.titleMedium)
            Text(
                "Dentro do app: abra o exercício e use “Adicionar foto/vídeo” na questão desejada (pode escolher várias). " +
                    "Os arquivos são copiados para o armazenamento privado do app, sem limite de quantidade ou tamanho " +
                    "(só o espaço livre do aparelho). A questão ganha automaticamente o menor código [EX] livre.\n\n" +
                    "Por ZIP: as mídias ficam na pasta “media”, dentro da MESMA pasta do TXT, em uma subpasta com o nome " +
                    "do exercício. Cada arquivo começa com o código da questão: E1.jpg, E2.mp4, E2_2.png (várias mídias " +
                    "na mesma questão). Formatos: jpg, jpeg, png, gif, webp, bmp, heic, heif, mp4, m4v, mov, 3gp, webm, mkv, avi."
            )

            Text("Exportar e importar (ZIP)", style = MaterialTheme.typography.titleMedium)
            Text(
                "Na tela inicial, menu “⋮” > “Exportar cursos (ZIP)”: escolha os cursos e o local do arquivo. " +
                    "Estrutura do ZIP:\n" +
                    "Curso/\n" +
                    "  Exercício A.txt\n" +
                    "  Pasta 1/\n" +
                    "    Exercício B.txt\n" +
                    "    media/Exercício B/E1.jpg, E2.mp4\n" +
                    "  media/Exercício A/E1.jpg\n\n" +
                    "“Importar cursos (ZIP)” lê esse mesmo formato: cada pasta de primeiro nível vira um curso novo, " +
                    "com pastas, exercícios e mídias. Uma prévia mostra o resumo e os problemas antes de gravar. " +
                    "Capas de curso/pasta/exercício não são incluídas no ZIP."
            )

            Text("Praticar", style = MaterialTheme.typography.titleMedium)
            Text(
                "“Iniciar exercício” mostra uma questão por vez, com uma barra dividida em um espaço por questão: " +
                    "fica verde ao acertar e vermelha ao errar. No final você pode refazer todas ou só as que errou. " +
                    "A ordem das questões e das alternativas pode ser embaralhada na tela do exercício."
            )

            Text("Exemplo (pode copiar)", style = MaterialTheme.typography.titleMedium)
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                SelectionContainer {
                    Text(
                        text = EXAMPLE,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            OutlinedButton(
                onClick = {
                    clipboard.setText(AnnotatedString(EXAMPLE))
                    copied = true
                }
            ) { Text(if (copied) "Exemplo copiado!" else "Copiar exemplo") }

            Text("Sinais de Libras", style = MaterialTheme.typography.titleMedium)
            Text(
                "Em um curso ou pasta, toque em “Adicionar” > “Nova pasta de sinais (Libras)”. Dentro dela, " +
                    "“Adicionar sinal” abre o cadastro: várias fotos e/ou vídeos, sinal simples ou composto " +
                    "(o composto usa a lista de sinais já cadastrados, com busca fixa no topo), nome e contexto " +
                    "(família, cidades, países…). Um sinal recém-cadastrado conta como NÃO aprendido; ele passa a " +
                    "aprendido ao ser acertado de primeira na prática, ou quando você o marca manualmente."
            )
            Text(
                "“Organizar” muda a lista: por contexto, ordem alfabética, ordem de aprendizado ou simples/compostos. " +
                    "A barra de cada sinal mostra o nível de prática: acertos de primeira nos últimos 30 dias " +
                    "(10 acertos = barra cheia); sem praticar, ela diminui sozinha. Ao pesquisar, aparecem os sinais " +
                    "que mais combinam, com a mídia grande e as setas ‹ › para trocar de foto/vídeo."
            )
            Text(
                "“Praticar sinais” (abaixo da pasta de sinais) pede 3 quantidades, até 50 cada: sinais que você já " +
                    "aprendeu, sinais novos e sinais aprendidos que você não pratica há 6 meses. Modos: sinal → nome, " +
                    "nome → sinal ou mesclado. Errou uma opção? Ela fica cinza e você tenta outra; acertou, avança."
            )

            Text("Significados, classificações e composição", style = MaterialTheme.typography.titleMedium)
            Text(
                "Cada sinal pode ter vários significados, cada um com definição, exemplos de frases e classificações " +
                    "gramaticais próprias (Outro, Substantivo, Verbo, Adjetivo, Advérbio, Pronome, Numeral, Articulador de " +
                    "pergunta, Conjunção, Preposição, Interjeição e Classificador). Sinais compostos guardam os componentes " +
                    "em ordem, podem usar sinais de qualquer pasta e o app impede ciclos (um sinal nunca é componente de si mesmo). " +
                    "Ao excluir um sinal usado em composições, o app mostra quais são antes de confirmar. " +
                    "Na tela do sinal, toque em um componente para ver a mídia dele (só um toca por vez)."
            )
            Text(
                "Nomes das mídias: nome do sinal em minúsculas, sem acentos nem espaços, + ft (foto) ou vd (vídeo) + med + número. " +
                    "Ex.: paidamaeftmed1.jpg, paidamaevdmed1.mp4. Fotos e vídeos têm numerações independentes, sempre sem lacunas; " +
                    "ao reordenar, remover ou renomear o sinal, os nomes de exportação se ajustam sozinhos. " +
                    "(Por segurança, os arquivos no aparelho mantêm um nome interno fixo.)"
            )
            Text("Arquivos TXT de sinais e de gramática", style = MaterialTheme.typography.titleMedium)
            Text(
                "Em “Arquivos”, cada pasta de sinais exporta e importa TXT. Cada sinal é um bloco numerado: [1sinal], [1media], " +
                    "[1simples], [1composto], [1classificação], [1significados], seguidos dos campos da versão 2 " +
                    "([1m.nome], [1m.def], [1m.ex], [1m.cl], [1m.obs], [1id], [1composto_ids], [1contexto], [1aprendido], " +
                    "[1observacoes], [1pasta]). Textos usam o escape \\n (quebra de linha), \\\\ (barra) e \\; (ponto e vírgula em listas). " +
                    "Ao importar, o app mostra os duplicados e deixa escolher entre importar como novo, ignorar, mesclar ou " +
                    "substituir (a substituição pede confirmação). Fotos e vídeos só vão no ZIP."
            )
            Text(
                "Pastas de gramática exportam/importam TXT com o cabeçalho [TIPO_ARQUIVO] GRAMATICA_LIBRAS e blocos " +
                    "[INICIO_MODO], [INICIO_MATERIAL], [INICIO_EXERCICIO], [INICIO_QUESTAO], [INICIO_PECA], [INICIO_REFERENTE] " +
                    "e [INICIO_RELACAO]. O ZIP de um curso leva tudo: exercícios, mídias, sinais e gramática, com um " +
                    "manifesto que confere o tamanho e o SHA-256 das mídias."
            )

            Text("Gramática da Libras", style = MaterialTheme.typography.titleMedium)
            Text(
                "Em um curso ou pasta, toque em “Adicionar” > “Nova pasta de gramática (Libras)”. Há dois modos: " +
                    "gramática básica (estrutura de frases) e gramática espacial (uso do espaço de sinalização). " +
                    "Cada modo tem material de estudo (títulos, textos, links e vídeos abertos fora do app), exercícios-base " +
                    "(Fácil, Médio ou Difícil, com quantidade-alvo opcional que cria rascunhos) e prática."
            )
            Text(
                "Cada questão tem a frase em português, peças (inclusive distratoras), respostas aceitas (a principal e " +
                    "alternativas), dicas, explicação e uma observação só para você. As peças são comparadas pelo identificador interno, " +
                    "não pelo texto: peças repetidas não se confundem. No modo espacial, os referentes são arrastados no quadro e a " +
                    "avaliação pode ser por zonas-alvo, posições relativas ou disposição livre. Questões incompletas ficam salvas como " +
                    "rascunho e nunca aparecem na prática. Na prática, monte a frase tocando nas peças (segure e arraste para reordenar), " +
                    "veja o resultado em uma barra verde/vermelha e refaça tudo ou só os erros."
            )

            Text("Nesta versão", style = MaterialTheme.typography.titleMedium)
            Text(
                "O andamento de uma prática fica só na memória (se o app for fechado, recomeça). " +
                    "Ainda não disponíveis: vídeos do YouTube dentro do app e Google Drive."
            )
        }
    }
}
