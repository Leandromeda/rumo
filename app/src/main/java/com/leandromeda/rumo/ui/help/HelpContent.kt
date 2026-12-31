package com.leandromeda.rumo.ui.help

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.ui.graphics.vector.ImageVector

data class QuickStartStep(
    val number: Int,
    val title: String,
    val description: String
)

data class HelpTopic(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val bullets: List<String>,
    val tip: String? = null
)

enum class TutorialTarget {
    TRIPS_HOME,
    CREATE_TRIP_GUIDE,
    TRIP_EXPENSES,
    ADD_EXPENSE_RECEIPT,
    TRIP_SETTLEMENTS,
    SYNC_HUB,
    SETTINGS_OVERVIEW
}

data class TutorialStep(
    val target: TutorialTarget,
    val title: String,
    val description: String,
    val actionHint: String,
    val icon: ImageVector,
    val requiresTripNote: String? = null
)

/**
 * Single source of truth for the in-app Help Guide and Interactive Step-by-Step Tutorial.
 * Keep this catalog updated whenever features are added or changed in Rumo.
 */
object HelpContent {

    val firstTripSteps: List<QuickStartStep> = listOf(
        QuickStartStep(
            number = 1,
            title = "Crie sua viagem",
            description = "Na tela inicial, toque em \"Nova viagem\", dê um nome (ex.: Florianópolis), escolha a moeda e adicione os nomes dos amigos."
        ),
        QuickStartStep(
            number = 2,
            title = "Convide seus colegas",
            description = "Abra a viagem, toque em Sincronizar (ícone de nuvem/sync) e compartilhe o código da viagem. No celular do amigo, basta tocar no ícone de link na tela inicial e colar o código."
        ),
        QuickStartStep(
            number = 3,
            title = "Registre os gastos",
            description = "Toque em \"+ Novo gasto\". Use Compartilhado para dividir com o grupo ou Particular para anotar despesas só suas. Escaneie o QR Code ou tire foto da nota para preencher automático!"
        ),
        QuickStartStep(
            number = 4,
            title = "Veja os acertos prontos",
            description = "Na aba Acertos, o Rumo calcula automaticamente o saldo de cada pessoa e o menor número de transferências para zerar as contas da viagem."
        )
    )

    val topics: List<HelpTopic> = listOf(
        HelpTopic(
            id = "trips_profile",
            title = "Viagens, Período, Roteiro e Participantes",
            subtitle = "Criação, edição pelo criador, datas automáticas e rota ida e volta",
            icon = Icons.Rounded.Explore,
            bullets = listOf(
                "No primeiro acesso você informa seu nome — ele aparece automaticamente como seu perfil nas novas viagens.",
                "Crie quantas viagens quiser com nome, destino, moeda (BRL, USD, EUR etc.) e lista inicial de amigos. Para destinos no Brasil, o card da viagem na tela inicial exibe automaticamente a bandeira do estado.",
                "Período automático da viagem: o Rumo identifica de que dia a que dia foi a viagem com base no primeiro e no último dia de gasto registrado, exibindo o intervalo e a duração em dias no topo da viagem e na lista inicial.",
                "Roteiro Ida e Volta (aba Rota): informe a partida, quantas paradas quiser (na ida e, se desejar, cidades diferentes na volta) e o destino com busca gratuita (Photon/OpenStreetMap), mapa vetorial 60 fps (MapLibre + OpenFreeMap com modo Claro Liberty 3D e Escuro), filtro visual Todos / Ida / Volta com rótulos claros nos pontos, distância/tempo (OSRM) e atalho gratuito para o Google Maps.",
                "Editar detalhes da viagem: quem criou a viagem pode alterar o nome, o destino e a moeda a qualquer momento pelo ícone de lápis ou pelo menu \"Editar viagem\" no topo da viagem — as mudanças são sincronizadas com os colegas.",
                "Você pode adicionar amigos antes mesmo de eles instalarem o app: quando sincronizarem depois, os nomes iguais são vinculados automaticamente.",
                "Na aba Pessoas dentro da viagem você pode adicionar/remover participantes e definir qual participante representa \"Você\" neste aparelho."
            ),
            tip = "Você pode alterar seu nome padrão a qualquer momento em Ajustes > Seu perfil."
        ),
        HelpTopic(
            id = "shared_vs_private",
            title = "Gastos Compartilhados vs. Particulares",
            subtitle = "Divisão em grupo, gasto já quitado por ambos/todos ou controle individual",
            icon = Icons.Rounded.Groups,
            bullets = listOf(
                "Compartilhado (padrão): entra no rateio da viagem, atualiza os acertos e é sincronizado com os colegas.",
                "Ambos / Todos pagaram (quitado): na opção \"Pago por\", você pode escolher \"Ambos pagaram (quitado)\" (ou \"Todos pagaram (quitado)\") para registrar um gasto dividido igualmente e já pago por cada pessoa — ele entra no total da viagem, na sua cota e nos gráficos, sem gerar saldo pendente nos acertos.",
                "Permissão de edição: apenas quem registrou o gasto ou quem criou a viagem pode editar ou excluir um gasto compartilhado. Os demais colegas abrem o registro em modo somente leitura (podendo conferir itens, ampliar a foto e abrir a Nota SEFAZ).",
                "Particular: serve para acompanhar seus gastos pessoais da viagem; fica salvo apenas no seu celular e nunca é enviado na sincronização.",
                "A descrição é opcional — se ficar em branco, o app usa automaticamente o nome da categoria escolhida (Alimentação, Bebida, Hospedagem, Transporte, Combustível, Entretenimento, Mercado, Compras ou Outros).",
                "Combustível por km rodado: na tela de gasto, abra \"Calcular por km rodado\" para lançar a distância percorrida (ou puxar a distância da rota da viagem com 1 toque), escolher o tipo de combustível (Gasolina, Gas. Aditivada, Etanol, Diesel ou GNV), informar o preço e a autonomia do carro — o Rumo calcula automaticamente o consumo e o valor exato, lembrando seu carro e preço para os próximos lançamentos.",
                "Alternar entre Compartilhado e Particular preserva todos os campos preenchidos, e o app pede confirmação antes de descartar alterações não salvas.",
                "Ao salvar ou editar um gasto, uma borda luminosa animada destaca o registro recém-salvo na lista."
            )
        ),
        HelpTopic(
            id = "qr_code_sefaz",
            title = "Nota Fiscal por QR Code (NFC-e / SAT)",
            subtitle = "Leitura direta da SEFAZ com link oficial salvo para o grupo",
            icon = Icons.Rounded.QrCodeScanner,
            bullets = listOf(
                "Na tela de gasto, toque em \"Ler QR Code da nota (NFC-e / SAT)\" para apontar a câmera para o QR Code impresso no cupom.",
                "O Rumo consulta o portal da SEFAZ (ou lê cupons SAT de SP offline) e importa o valor original de cada item da nota, o estabelecimento, a data e o valor total efetivamente pago (Valor a pagar) — sem ratear descontos globais proporcionalmente entre itens que não tiveram desconto.",
                "Em estados cujo portal exige verificação humana (como a caixinha de confirmação em Santa Catarina), o app abre a página oficial da SEFAZ dentro do próprio Rumo: basta você marcar a caixa e os dados são importados assim que a nota aparecer (com opções de Recarregar e Abrir no navegador se o portal oscilar).",
                "A URL oficial presente no QR Code fica salva junto com o gasto e é sincronizada com os colegas — qualquer pessoa do grupo pode tocar no botão \"Nota SEFAZ\" no card do gasto ou na tela de edição para consultar a fonte original."
            ),
            tip = "Mesmo após importar os itens, você pode excluir itens individuais (ex.: um item só seu) e o valor total é recalculado automaticamente."
        ),
        HelpTopic(
            id = "ocr_discounts",
            title = "Foto da Nota (OCR Offline) e Descontos",
            subtitle = "Reconhecimento sem internet pela Câmera ou Galeria",
            icon = Icons.Rounded.CameraAlt,
            bullets = listOf(
                "Anexe uma foto pela Câmera ou Galeria: o reconhecimento de texto (ML Kit OCR) roda 100% offline no aparelho.",
                "Descontos discriminados em itens específicos do cupom são aplicados automaticamente apenas quando precedidos pelo sinal de menos (-) — como -4,90 ou -R$ 4,90 — ajustando somente aquele item sem subtrair duas vezes.",
                "Quando a nota traz apenas um desconto geral no rodapé (sem discriminar por item), o app preserva o valor original de cada item e usa o Valor a pagar como total.",
                "Cada item com desconto discriminado exibe o selo \"Desconto aplicado\" na lista detalhada, e você pode ampliar a foto, adicionar ou remover itens."
            )
        ),
        HelpTopic(
            id = "group_by_day",
            title = "Gráficos Visuais e Organização por Dia",
            subtitle = "Resumo visual por categoria/dia e subtotais diários automáticos",
            icon = Icons.Rounded.CalendarToday,
            bullets = listOf(
                "No topo da aba Gastos, o cartão recolhível \"Resumo visual\" exibe um gráfico de rosca por categoria (com cores, percentuais e valores) e um gráfico de barras por dia quando a viagem tiver gastos em 2 ou mais dias.",
                "Os gráficos respeitam o filtro ativo (Todos, Compartilhados ou Particulares) em tempo real.",
                "Todos os lançamentos ficam sempre organizados automaticamente por data (Hoje, Ontem e datas anteriores), exibindo o subtotal de cada dia.",
                "Você não precisa preencher data ao registrar um gasto — o app usa Hoje automaticamente, e você pode escolher outra data no botão discreto ao final do formulário."
            )
        ),
        HelpTopic(
            id = "settlements",
            title = "Acertos Automáticos, PIX do Momento e Acerto Total",
            subtitle = "Quem deve para quem, quitação parcial ou total e histórico sincronizado",
            icon = Icons.Rounded.AccountBalanceWallet,
            bullets = listOf(
                "O cartão de resumo mostra o total compartilhado, seus gastos particulares, sua cota na viagem e seu saldo final (a receber ou a pagar).",
                "A aba Acerto lista o balanço individual de cada amigo com barras comparativas entre quanto cada pessoa pagou e sua cota na viagem, além de calcular o menor número de transferências para quitar tudo.",
                "Chave PIX preferencial: cadastre sua chave PIX (Celular, E-mail, CPF/CNPJ ou Aleatória) em Ajustes > Chave PIX para recebimento. Ela é sincronizada com as viagens do grupo e aparece com cópia em 1 toque nos cartões da aba Acerto, no diálogo de registrar PIX, na aba Pessoas, no resumo em texto e no relatório em PDF.",
                "Registrar acerto do momento (PIX): toque em \"Registrar PIX\" na transferência sugerida (ou em \"Registrar acerto avulso\") para registrar um pagamento parcial ou completo que abate/zera a dívida naquele instante sem alterar o total de gastos da viagem.",
                "Acerto total (várias transferências): quando houver 2 ou mais transferências pendentes no grupo, o botão \"Acerto total\" permite quitar todas de uma só vez e zerar a viagem — se novos gastos surgirem depois, apenas a diferença nova será cobrada.",
                "Histórico de acertos: todos os pagamentos registrados ficam salvos, sincronizados com o grupo e podem ser desfeitos por quem os registrou ou pelo criador da viagem.",
                "Relatório completo em PDF: pelo menu superior (⋮) ou pelo botão \"PDF\" na aba Acerto, gere um documento A4 offline com resumo financeiro, gráficos por categoria e por dia, roteiro, saldos, acertos e extrato detalhado (com itens, combustível e links SEFAZ) pronto para compartilhar no WhatsApp, e-mail ou Drive. Gastos particulares ficam ocultos por padrão e só entram no PDF se você ativar a opção.",
                "Você também pode compartilhar um resumo rápido em texto pelo menu superior ou pelo botão \"Resumo\" na aba Acerto."
            )
        ),
        HelpTopic(
            id = "sync_internet_bt",
            title = "Sincronização: Internet (E2EE) e Bluetooth",
            subtitle = "Mantenha todos atualizados online ou sem sinal",
            icon = Icons.Rounded.Sync,
            bullets = listOf(
                "Internet (E2EE): os gastos compartilhados são criptografados de ponta a ponta com AES-256-GCM usando uma chave derivada do código secreto da viagem — o servidor relay nunca consegue ler os dados.",
                "Com \"Envio automático\" ligado, cada novo gasto compartilhado sincroniza sozinho; você também pode tocar em \"Sincronizar agora\" na tela de Sincronização.",
                "Bluetooth offline: ideal para trilhas, aviões ou viagens sem internet. Um celular toca em \"Receber via Bluetooth\" e o outro escolhe o aparelho para trocar os gastos diretamente.",
                "Conflitos são resolvidos automaticamente (modelo CRDT LWW) sem perder gastos lançados offline por amigos diferentes."
            ),
            tip = "Gastos marcados como Particular nunca saem do seu aparelho em nenhuma sincronização."
        ),
        HelpTopic(
            id = "settings_receipt_photos",
            title = "Tema Claro/Escuro, Ajustes e Fotos de Notas",
            subtitle = "Aparência (Sistema, Claro ou Escuro), dados e regras do criador",
            icon = Icons.Rounded.Settings,
            bullets = listOf(
                "Aparência e Tema: o Rumo acompanha o tema do seu sistema por padrão, e você pode alternar livremente entre Sistema, Claro ou Escuro em Ajustes > Aparência.",
                "A sincronização de fotos anexadas das notas vem desativada por padrão para economizar internet e armazenamento.",
                "Você pode habilitá-la em Ajustes > Sincronizar fotos das notas fiscais (as fotos são compactadas em WebP e criptografadas ponta a ponta).",
                "Em viagens compartilhadas, prevalece sempre a configuração escolhida por quem criou a viagem.",
                "O link oficial da nota fiscal (QR Code SEFAZ) e a lista de itens são sempre sincronizados por serem leves e úteis para conferência do grupo.",
                "Atualizações no próprio app: ao abrir o Rumo, o app verifica silenciosamente se há uma nova versão publicada no GitHub e permite baixar e instalar a atualização direto pelo aplicativo (você também pode verificar manualmente em Ajustes > Verificar atualizações).",
                "Site oficial e código aberto: em Ajustes > Sobre o Rumo você acessa o site oficial do Rumo e o perfil do desenvolvedor @Leandromeda no GitHub."
            )
        )
    )

    val interactiveTutorialSteps: List<TutorialStep> = listOf(
        TutorialStep(
            target = TutorialTarget.TRIPS_HOME,
            title = "1. Sua central de viagens",
            description = "Aqui ficam todas as suas viagens. Cada cartão mostra o total compartilhado, seus gastos particulares com barra proporcional e quantas pessoas participam.",
            actionHint = "No topo você também pode entrar na viagem de um amigo usando o ícone de link.",
            icon = Icons.Rounded.Explore
        ),
        TutorialStep(
            target = TutorialTarget.CREATE_TRIP_GUIDE,
            title = "2. Crie sua primeira viagem",
            description = "Toque em \"Nova viagem\" (ou no botão abaixo) para informar o nome da viagem, o destino, a moeda e o nome dos amigos que vão com você.",
            actionHint = "Quem cria a viagem pode editar o nome, destino e moeda depois a qualquer momento.",
            icon = Icons.Rounded.AddCircleOutline
        ),
        TutorialStep(
            target = TutorialTarget.TRIP_EXPENSES,
            title = "3. Gráficos e gastos por dia",
            description = "Dentro da viagem, veja o resumo financeiro, os gráficos por categoria e por dia no \"Resumo visual\", e todos os lançamentos organizados por data com subtotais diários.",
            actionHint = "Gastos lidos por QR Code exibem o selo clicável \"Nota SEFAZ\" direto no cartão.",
            icon = Icons.Rounded.CalendarToday,
            requiresTripNote = "Crie sua primeira viagem para explorar esta tela ao vivo."
        ),
        TutorialStep(
            target = TutorialTarget.ADD_EXPENSE_RECEIPT,
            title = "4. Registrar gasto, QR Code e OCR",
            description = "Escolha Compartilhado (padrão) ou Particular. A descrição é opcional! Use \"Ler QR Code\" para importar itens e salvar a URL oficial da SEFAZ, ou tire foto (OCR offline) com ajuste automático de descontos (-).",
            actionHint = "Você pode excluir itens da lista da nota e o total recalcula na hora.",
            icon = Icons.AutoMirrored.Rounded.ReceiptLong,
            requiresTripNote = "Dentro de uma viagem, o botão \"+ Novo gasto\" abre este formulário."
        ),
        TutorialStep(
            target = TutorialTarget.TRIP_SETTLEMENTS,
            title = "5. Acertos automáticos",
            description = "Na aba Acertos, o Rumo mostra o saldo de cada participante com barras visuais (Pagou × Cota) e calcula o menor número de transferências para quitar todas as contas.",
            actionHint = "Sem planilhas: todos veem exatamente quem paga quanto e para quem.",
            icon = Icons.Rounded.AccountBalanceWallet,
            requiresTripNote = "Abra qualquer viagem e toque na aba Acertos."
        ),
        TutorialStep(
            target = TutorialTarget.SYNC_HUB,
            title = "6. Sincronize por Internet ou Bluetooth",
            description = "Compartilhe o código da viagem para sincronizar gastos compartilhados pela internet com criptografia ponta a ponta — ou troque dados offline via Bluetooth.",
            actionHint = "Seus gastos particulares nunca são compartilhados.",
            icon = Icons.Rounded.Sync,
            requiresTripNote = "Dentro de uma viagem, toque no ícone de sincronização no topo."
        ),
        TutorialStep(
            target = TutorialTarget.SETTINGS_OVERVIEW,
            title = "7. Tema, Ajustes e Ajuda",
            description = "Aqui você personaliza seu nome, escolhe o tema (Sistema, Claro ou Escuro) e decide se deseja sincronizar fotos das notas nas viagens que criar (desativado por padrão).",
            actionHint = "Pronto! Você já conhece tudo o que o Rumo faz.",
            icon = Icons.Rounded.Settings
        )
    )
}
