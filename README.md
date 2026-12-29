<p align="center">
  <img src="docs/assets/rumo_brand_icon.webp" alt="Ícone do Rumo" width="96" />
  &nbsp;&nbsp;
  <img src="docs/assets/maritaca_mascot.webp" alt="Maritaca do Rumo" width="84" />
</p>

<h1 align="center">Rumo</h1>

<p align="center">
  <strong>Contas de viagem sem planilhas — Compartilhado &amp; Particular</strong><br />
  Aplicativo Android nativo, moderno e minimalista para registrar gastos em viagens entre amigos, com acerto automático, leitura de notas fiscais (QR Code SEFAZ e OCR offline), roteiro ida e volta com mapa 3D gratuito e sincronização por Internet (E2EE) ou Bluetooth offline.
</p>

<p align="center">
  <a href="https://leandromeda.github.io/rumo/">
    <img src="https://img.shields.io/badge/Site%20Oficial-GitHub%20Pages-0F6E64?style=for-the-badge" alt="Site Oficial" />
  </a>
  <a href="https://github.com/Leandromeda/rumo/releases/latest">
    <img src="https://img.shields.io/github/v/release/Leandromeda/rumo?style=for-the-badge&color=C65D3B&label=Baixar%20APK" alt="Última Release" />
  </a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Kotlin-2.0%20%2B%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin 2.0 + Compose" />
</p>

---

## 🌐 Site & Download

- **Site oficial:** [leandromeda.github.io/rumo](https://leandromeda.github.io/rumo/)
- **Baixar a última versão (APK assinado):** [GitHub Releases](https://github.com/Leandromeda/rumo/releases/latest)
- **Atualizações automáticas:** ao abrir o aplicativo, o Rumo verifica novas versões no GitHub e permite baixar e instalar a atualização direto pelo app, preservando todos os seus dados.

---

## ✨ Principais Recursos

### 💸 Compartilhado, Quitado ou Particular
- **Compartilhado (padrão):** divide automaticamente em centavos exatos (sem perda de arredondamento) entre os participantes escolhidos e entra no acerto do grupo.
- **Ambos / Todos pagaram (quitado):** registre gastos já rachados na hora — entram no total da viagem, na cota de cada pessoa e nos gráficos, sem gerar saldo pendente.
- **Particular:** controle individual salvo **apenas no seu aparelho**, nunca sincronizado com terceiros, somado ao seu **Meu custo total** (`Minha cota nos compartilhados + Meus particulares`).
- **9 categorias organizadas:** Alimentação, Bebida, Hospedagem, Transporte, Combustível, Entretenimento, Mercado, Compras e Outros — com descrição opcional (usa o nome da categoria automaticamente se ficar em branco).

### 🧾 Notas Fiscais (QR Code SEFAZ + OCR Offline)
- **QR Code NFC-e / SAT:** importa itens com seus valores originais, estabelecimento, data e o **Valor a pagar** direto da SEFAZ (com suporte à verificação humana dentro do app quando o portal estadual exigir) e salva o link oficial **Nota SEFAZ** sincronizado para todo o grupo consultar.
- **Foto da nota (OCR 100% offline):** reconhecimento local via Google ML Kit, com detecção de descontos discriminados por item (`-`), ampliação da imagem e exclusão de itens com recálculo imediato do total.
- **Sincronização de fotos sob controle do criador:** desativada por padrão para economizar dados; pode ser ativada em *Ajustes* (prevalecendo sempre a preferência de quem criou a viagem).

### 📊 Gráficos, Agrupamento por Dia e Acertos Automáticos
- **Acertos otimizados:** casamento exato 1-para-1 seguido de simplificação *min-cash-flow* determinística, exibindo o menor número de transferências e resumo pronto para compartilhar no WhatsApp.
- **Resumo visual:** gráfico de rosca por categoria, barras por dia, comparativo visual **Pagou × Cota** por participante e período automático da viagem calculado do primeiro ao último dia de gastos.
- **Organização permanente por data:** gastos agrupados por dia (*Hoje*, *Ontem* e datas anteriores) com subtotais diários automáticos.

### 🗺️ Roteiro Ida e Volta (100% Gratuito)
- Planeje **Partida**, **Paradas na ida**, **Destino** e **Paradas diferentes na volta** com busca gratuita (**Photon / OpenStreetMap**), cálculo de distância e tempo (**OSRM**), mapa vetorial 60 fps (**MapLibre + OpenFreeMap** em modo Claro 3D e Escuro), filtro *Todos / Só Ida / Só Volta* e atalho direto para abrir a rota no Google Maps.

### 🔐 Sincronização Dupla (Internet E2EE + Bluetooth Offline)
- **Internet (E2EE):** cada viagem tem um código único (`RUMO-XXXX-XXXX`). Os dados compartilhados são compactados com GZIP, criptografados localmente com **AES-256-GCM** (chave derivada via PBKDF2-HMAC-SHA256) e mesclados sem conflito via **CRDT Last-Write-Wins** (relay HTTPS configurável).
- **Bluetooth Offline (P2P):** sincronização bidirecional direta via **Bluetooth Classic RFCOMM** para viagens sem sinal de internet.
- **Permissões de edição:** apenas o autor do gasto ou o criador da viagem podem editar ou excluir gastos compartilhados; apenas o criador altera nome, destino e moeda da viagem.

### 🎨 Experiência & Personalização
- **Splash screen animada**, identidade visual com a mascote maritaca, tema **Sistema / Claro / Escuro**, destaque animado no gasto recém-salvo, **Guia de Ajuda completo** e **Tour interativo passo a passo** dentro do próprio app.

---

## 🛠️ Arquitetura e Stack

| Camada | Tecnologia |
|---|---|
| **Linguagem** | Kotlin 2.0 |
| **Interface** | Jetpack Compose + Material 3 (Edge-to-Edge) |
| **Arquitetura** | Clean Architecture + MVVM / UDF (`StateFlow`) |
| **Persistência** | Room (SQLite, offline-first) |
| **Sincronização Internet** | OkHttp 4 + AES-256-GCM + GZIP + CRDT LWW |
| **Sincronização Offline** | Android Bluetooth Classic RFCOMM bidirecional |
| **Notas Fiscais** | Google Play Services Barcode Scanner + Jsoup + ML Kit OCR offline |
| **Mapas & Rotas** | MapLibre Native Android + OpenFreeMap + Photon/Nominatim + OSRM |
| **Atualizações** | Verificação via GitHub Releases API + instalação via `FileProvider` |
| **Build & CI/CD** | Gradle Kotlin DSL + GitHub Actions + Keystore permanente nos Secrets |

---

## 🚀 Como Compilar Localmente

```bash
git clone https://github.com/Leandromeda/rumo.git
cd rumo
./gradlew testDebugUnitTest assembleDebug
```

Para gerar builds de release assinadas, o workflow [.github/workflows/android-release.yml](.github/workflows/android-release.yml) executa os testes unitários, assina o APK com a keystore permanente armazenada nos Secrets do repositório (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) e publica automaticamente a release a cada tag `v*`.
