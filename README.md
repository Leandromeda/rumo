# Rumo — Contas de Viagem

Aplicativo Android nativo, moderno e minimalista (**Kotlin + Jetpack Compose + Material 3**) para registrar gastos de viagens entre amigos (1 ou mais pessoas), separando **gastos compartilhados (padrão)** de **gastos particulares (monitoramento individual)**, com sincronização **via Internet (E2EE)** e **via Bluetooth (offline P2P)**.

---

## Principais Recursos

- **Compartilhado (padrão) vs. Particular:**
  - Todo novo gasto já inicia como **Compartilhado** (escolhendo quem pagou e quais amigos dividem, com divisão exata em centavos sem perda de arredondamento).
  - Com 1 toque, alterne para **Particular**: o gasto fica salvo apenas no banco local do seu aparelho, **nunca é sincronizado**, não entra no rateio do grupo e compõe o seu **Custo Total na Viagem** (`Minha cota nos compartilhados + Meus particulares`).
- **Acerto de Contas Simplificado:**
  - Algoritmo de simplificação de dívidas (*min-cash-flow*) que calcula o menor número de transferências para zerar a viagem, com envio de resumo pronto para WhatsApp.
- **Sincronização via Internet (Criptografia Ponta a Ponta — E2EE):**
  - Cada viagem possui um código único (`RUMO-XXXX-XXXX`).
  - Os dados compartilhados são compactados (GZIP), criptografados localmente com **AES-256-GCM** (chave derivada do código via PBKDF2-HMAC-SHA256) e sincronizados via relay HTTPS (`ntfy.sh` padrão, configurável nos Ajustes) usando merge **CRDT Last-Write-Wins** livre de conflitos.
- **Sincronização via Bluetooth (Offline P2P):**
  - Sincronização bidirecional direta entre celulares via **Bluetooth Classic RFCOMM**, ideal para viagens sem sinal de internet (praia, trilha, estrada, avião).
- **Design Minimalista & Iconografia:**
  - Ícone adaptativo vetorial (incluindo versão monocromática Material You para Android 13+), modo Claro/Escuro/Sistema, tipografia com numerais tabulares (`tnum`) e categorias com ícones semânticos.

---

## Arquitetura e Stack

| Camada | Tecnologia |
|---|---|
| Linguagem | Kotlin 2.0 |
| UI | Jetpack Compose + Material 3 (Edge-to-Edge) |
| Arquitetura | Clean Architecture + MVVM / UDF (`StateFlow`) |
| Persistência | Room (SQLite, offline-first) |
| Sincronização Internet | OkHttp 4 + AES-256-GCM + GZIP + CRDT LWW |
| Sincronização Offline | Android Bluetooth Classic RFCOMM bidirecional |
| Serialização | `kotlinx.serialization` |
| Build & CI/CD | Gradle Kotlin DSL + GitHub Actions + Keystore permanente nos Secrets |

---

## Assinatura Permanente & GitHub Secrets

Todas as builds de release são assinadas com a mesma keystore permanente (RSA 4096 bits, esquemas v1 + v2 + v3) armazenada nos Secrets do repositório:

- `KEYSTORE_BASE64`
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

Isso garante atualizações contínuas no Android sem precisar desinstalar versões anteriores.

---

## Por que o download de `.apk` no GitHub às vezes trava em 100% no Android?

No Android (principalmente no **Google Chrome**), ao baixar um arquivo `.apk` diretamente de uma URL do GitHub:
1. O **Safe Browsing / Verificação Avançada do Chrome** retém o arquivo ao chegar em 100% para inspeção remota do pacote — em redes móveis ou para APKs recém-publicados fora da Play Store, essa etapa frequentemente fica travada indefinidamente em *"concluindo..."* (ou aguardando confirmação oculta na aba Downloads).
2. Links *raw* de arquivos commitados no repositório também não enviam cabeçalhos ideais de CDN/Range para o Download Manager do Android.

**Como resolvemos no Rumo:**
- O APK é compilado, alinhado (`zipalign`), assinado (v1+v2+v3) e publicado exclusivamente em **GitHub Releases** (servido pela CDN de Releases com `Content-Length` exato).
- Cada Release inclui **dois arquivos**:
  - `Rumo-vX.Y.Z.apk` — instalador direto.
  - `Rumo-vX.Y.Z-apk.zip` — mesmo APK compactado em `.zip`, que **não aciona o travamento do scanner de APK do Chrome** e conclui o download instantaneamente; basta tocar no `.zip` pelo app Arquivos do Android e instalar o `.apk`.
