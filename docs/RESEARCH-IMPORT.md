# Pesquisa: importação e provedores

Data da pesquisa: 2026-12-06. Testes feitos com requisições reais a partir do Windows, sem login.

## Spotify sem OAuth

### spotify-url-info (microlinkhq) — v3.3.3, Node.js

- Não usa a Web API. Baixa a página **embed** pública
  (`https://open.spotify.com/embed/{tipo}/{id}`) e lê o JSON embutido. Três formatos são
  tentados, nesta ordem: `<script id="resource">` (base64), `initial-state` (base64) e
  `__NEXT_DATA__`. Hoje a página usa `__NEXT_DATA__` →
  `props.pageProps.state.data.entity`.
- Funções:
  - `getData(url)`: o objeto `entity` cru.
  - `getPreview(url)`: título, tipo, primeira faixa, artista, imagem maior, prévia MP3, link.
  - `getTracks(url)`: `trackList` mapeado para `{ name, artist, duration, previewUrl, uri }`.
  - `getDetails(url)`: `preview` + `tracks` juntos.
- Dependências: `spotify-uri` (parse/format de URLs) e `himalaya` (parser HTML), além de um
  `fetch` injetado pelo chamador.
- Campos reais de cada faixa no embed (verificado): `uri`, `uid`, `title`, `subtitle`
  (artistas já concatenados), `duration` (ms), `isExplicit`, `isPlayable`,
  `playabilityReason`, `audioPreview.url`. **Não há álbum nem ISRC** por faixa. A capa vem
  só da playlist (`coverArt.sources`).
- **Limite verificado: 100 faixas.** "All Out 80s" tem 150 faixas (`music:song_count` na
  página `open.spotify.com/playlist/...`) e o embed devolveu 100. "Today's Top Hits"
  (50 faixas) veio completa.

**Conclusão para Android:** a lógica é pequena (uma requisição HTTP + parse de JSON) e não
precisa de Node. Portar para Kotlin com OkHttp + kotlinx.serialization é a opção mais leve.
Não há motivo para embutir um runtime JS.

### SpotifyScraper (AliAkhtari78) — v3.9.2, Python

- Endereço correto: <https://github.com/AliAkhtari78/SpotifyScraper>, docs em
  spotifyscraper.readthedocs.io. PyPI: `spotifyscraper`.
- Núcleo depende só de `httpx`; Playwright é extra opcional (`[browser]`).
- Python não roda nativamente num app Android sem empacotar um interpretador
  (Chaquopy etc.). Útil como referência, inadequado como dependência.

### spotify-playlist-importer (D3OXY) — Node 22 + Playwright 1.64

- Abre Chromium anônimo por importação, deixa a página do Spotify criar a sessão de
  convidado e rola a lista até o fim. README relata 275/275 faixas.
- Playwright exige Chromium completo controlado por CDP a partir de Node: **não existe no
  Android**. Uma WebView automatizada imitando isso seria frágil, pesada e próxima de
  contornar o controle de acesso do serviço. **Descartado.**

### Exportify (watsonbox)

- Web app com OAuth do próprio usuário; exporta CSV UTF-8. Colunas:
  `Track URI, Track Name, Artist URI(s), Artist Name(s), Album URI, Album Name,
  Album Artist URI(s), Album Artist Name(s), Album Release Date, Album Image URL,
  Disc Number, Track Number, Track Duration (ms), Track Preview URL, Explicit?,
  Popularity, ISRC, Added By, Added At` (+ gêneros e audio features opcionais).
- É o caminho **completo** (sem limite de 100, com álbum e ISRC, inclui playlists privadas
  do próprio usuário) e não exige nada do Muteify: o usuário exporta lá e importa o CSV aqui.
  O parser CSV do Muteify vai reconhecer esses cabeçalhos.

### Decisão

1. **Link do Spotify:** porte em Kotlin da leitura do embed (método do spotify-url-info).
   Até 100 faixas, só playlists/álbuns públicos. Quando a página pública indicar mais faixas
   que as recebidas, o app avisa que a importação é parcial e sugere o CSV do Exportify.
2. **CSV do Exportify:** importação completa, com ISRC e álbum, que melhoram o matching.

### Riscos documentados do scraping do embed

- **Fragilidade:** o formato já mudou três vezes (`resource` → `initial-state` →
  `__NEXT_DATA__`). O parser terá os três caminhos e falhará com mensagem clara.
- **Mudanças no Spotify:** o embed pode passar a exigir token, reduzir o limite ou mudar
  campos sem aviso.
- **Playlists privadas:** inacessíveis. O app não tenta obter sessão nem token.
- **Limite:** 100 faixas por embed.
- **Bloqueio/rate limit:** possível. Uma requisição por importação iniciada pelo usuário,
  sem varredura em massa, com timeout e até 3 tentativas.
- **Termos:** os Termos de Uso do Spotify restringem extração automatizada de conteúdo.
  A leitura é de metadados públicos, iniciada pelo usuário, sem áudio e sem contornar
  autenticação. A opção recomendada para listas completas é o CSV do Exportify (API oficial
  com consentimento do usuário).

## YouTube e YouTube Music

**Atualização (2026-12-06):** a pedido do usuário a chave foi removida. Alternativas
testadas sem chave: oEmbed (só título e capa de um item), RSS de playlist (só 15 itens),
página HTML (2 MB por 100 itens) e o cliente web do YouTube Music (`youtubei/v1`,
`WEB_REMIX`): este devolve artista, álbum, duração e capa, pagina por continuação e
oferece busca filtrada por músicas oficiais. Foi o escolhido. Risco: não é documentado e
os Termos do YouTube restringem acesso automatizado.

Abordagem anterior: Importação via **YouTube Data API v3** (chave de desenvolvedor, cota padrão de 10 000
unidades/dia). Cada chamada `playlists.list`, `playlistItems.list` (50 itens) e
`videos.list` (50 ids) custa 1 unidade. Playlists do YT Music são playlists comuns
(`list=PL…`, álbuns `OLAK5uy_…`, ou `/browse/VL{id}`); a mesma API as lê.

Descartado: raspar `youtube.com`/`music.youtube.com` ou usar a API interna (InnerTube),
pois os Termos do YouTube proíbem acesso automatizado fora da API. Mixes (`RD…`),
Curtidas (`LL`) e Assistir mais tarde (`WL`) exigem OAuth do usuário; não suportados.

A API não tem campo de artista. Heurística em `YouTubeTitleParser`: canal "X - Topic" →
artista X; senão "Artista - Música" no título; senão o nome do canal sem "VEVO".

## Provedores de reprodução

| Provedor | API | Autenticação | Streaming em player externo | Observações |
| --- | --- | --- | --- | --- |
| **Audius** | `api.audius.co/v1` | nenhuma; parâmetro `app_name` | Sim. `/v1/tracks/{id}/stream` responde 302 para URL assinada de um nó | Verificado: busca e redirect funcionam. A URL assinada tem timestamp: tratar expiração. Campo `isrc` existe (frequentemente nulo). |
| **SoundCloud** | API oficial | OAuth 2.1 com `client_id`/`client_secret` registrados | Só via API com credenciais | O registro de apps é restrito. Extrair `client_id` do site seria contornar o controle: **não será feito**. Integração só se o usuário tiver credenciais próprias. |
| **Jamendo** | `api.jamendo.com/v3.0` | `client_id` gratuito (cadastro) | Sim (músicas Creative Commons), com atribuição | Precisa de chave do desenvolvedor; guardar fora do código. |
| **Internet Archive** | `advancedsearch.php` + metadata | nenhuma | Arquivos públicos de domínio público/CC | Cobertura irregular para música comercial. |
| **Arquivos locais** | MediaStore / SAF | permissão `READ_MEDIA_AUDIO` | Sim | Funciona offline. |
| YouTube / YT Music | só descoberta de metadados | — | **Não**. Sem extração de áudio | Políticas do YouTube proíbem player alternativo e remoção de anúncios. |

Ordem de implementação proposta: Audius, depois Jamendo e Internet Archive (se houver
chave), SoundCloud apenas com credenciais do usuário. Arquivos locais saíram do escopo a
pedido do usuário.
