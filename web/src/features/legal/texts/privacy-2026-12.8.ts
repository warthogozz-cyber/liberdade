import type { LegalText } from '../legalText'

/**
 * The privacy policy `privacy-2026-12.8`: the `privacy-2026-12.7` text, adding the optional
 * Construtor module note (family boards storage, LGPD export, ephemeral viewer what-if simulations,
 * and read-only connected variables). Listed in `LegalDocuments.KEEPS_ACCEPTANCE` continuing
 * `privacy-2026-12.7`.
 */
export const privacy2026128Messages = {
  'policy.2026-12.8.intro':
    'Aqui você lê, em palavras simples, o que o Liberdade faz com os seus dados. Seguimos a Lei Geral de Proteção de Dados (LGPD), que garante o acesso fácil a estas informações (art. 9).',

  'policy.2026-12.8.who.title': 'Quem cuida dos seus dados?',
  'policy.2026-12.8.who.p1':
    'O controlador dos dados é {controller}. O controlador também atua como encarregado pelo tratamento de dados (LGPD, art. 41).',
  'policy.2026-12.8.who.p2': 'Para falar com o encarregado, escreva para {email}.',

  'policy.2026-12.8.data.title': 'Que dados guardamos e para quê?',
  'policy.2026-12.8.data.intro': 'Guardamos só o que o app precisa para funcionar:',
  'policy.2026-12.8.data.name': 'Seu nome e apelido, para a família saber quem é quem.',
  'policy.2026-12.8.data.email': 'O e-mail da sua conta Google, para você entrar.',
  'policy.2026-12.8.data.passkey':
    'A chave pública das suas passkeys. A chave privada fica no seu aparelho e nunca chega até nós.',
  'policy.2026-12.8.data.ledger':
    'Seus lançamentos, contas e categorias, além de tags, forma de pagamento, recorrências e lançamentos previstos, que são o motivo de o app existir.',
  'policy.2026-12.8.data.planning':
    'Seus orçamentos, metas e aportes, a reserva de emergência (contas marcadas e o custo mensal que você informou) e a marcação de gastos fixos, para planejar o dinheiro da família.',
  'policy.2026-12.8.data.learn':
    'Módulo opcional Aprender: guardamos apenas quais lições cada membro marcou como feitas, incluídas na exportação pessoal e apagadas ao sair da família ou excluir a conta. Os simuladores não guardam os valores digitados.',
  'policy.2026-12.8.data.builder':
    'Módulo opcional Construtor: guardamos os quadros, variáveis e tabelas da família enquanto ela existir, incluídos na exportação da família e apagados junto com ela. Simulações "e se?" feitas pelo Leitor ficam só na memória do aparelho, e variáveis conectadas apenas leem indicadores públicos ou totais da família.',
  'policy.2026-12.8.data.trail':
    'A trilha de atividade: o que foi feito na conta e quando. Ela não guarda IP nem valores, só o navegador e o sistema.',
  'policy.2026-12.8.data.consents':
    'Os aceites dos termos e os consentimentos que você deu ou recebeu.',
  'policy.2026-12.8.data.plan':
    'O plano da família: qual é, até quando vale e o tema de cor escolhido pela Família Fundadora.',
  'policy.2026-12.8.data.orders':
    'Os pedidos de compra do plano: o produto, o valor, as datas, o estado e os códigos do pagamento no Asaas.',
  'policy.2026-12.8.data.webhooks':
    'O registro dos avisos de pagamento que o Asaas nos manda: o tipo do aviso, os códigos, quando chegou e o resultado. O conteúdo do aviso não é guardado.',
  'policy.2026-12.8.data.payer':
    'Não guardamos CPF, cartão nem endereço de quem paga. Também não mandamos ao Asaas o nome nem o e-mail da sua conta Google.',
  'policy.2026-12.8.data.public':
    'O app busca indicadores públicos no Banco Central do Brasil. Nenhum dado seu ou da sua família sai nessa busca.',
  'policy.2026-12.8.data.import':
    'Importação de extrato. Quando você importa um extrato (OFX ou CSV), o arquivo é lido no seu aparelho e não é enviado nem guardado por nós. Só os lançamentos que você confirma vão para o Liberdade, como qualquer lançamento. Antes disso, para sugerir a categoria de cada linha, o app envia a descrição da linha, simplificada, e se ela é entrada ou saída. Não vão valor nem data, e essa descrição não fica guardada: a resposta é só a categoria sugerida. Para não repetir um lançamento que você excluiu, guardamos por 13 meses um código calculado a partir da linha do extrato (um hash), sem valor, data nem descrição. Esse código é apagado junto com a conta bancária ou com a família.',
  'policy.2026-12.8.data.cookie':
    'Usamos um cookie só, o de sessão, necessário para você entrar. Não há anúncio, não vendemos dados e não usamos rastreador.',

  'policy.2026-12.8.basis.title': 'Em que a lei nos autoriza a tratar esses dados?',
  'policy.2026-12.8.basis.intro': 'Cada dado tem a sua base legal (LGPD, art. 7º):',
  'policy.2026-12.8.basis.contract':
    'Execução do contrato: para oferecer o serviço que você pediu ao criar a conta. Vale também para o plano da família e para os pedidos de compra.',
  'policy.2026-12.8.basis.consent':
    'Consentimento específico de um responsável: para o Jovem usar o app (veja a próxima seção).',
  'policy.2026-12.8.basis.legal':
    'Obrigação legal e exercício de direitos: para guardar a trilha de atividade. Depois que a família é excluída, os pedidos pagos ficam guardados por obrigação legal (fiscal).',
  'policy.2026-12.8.basis.legitimate':
    'Legítimo interesse: para guardar o registro dos avisos de pagamento, por segurança e para achar erros. Esse registro não guarda o conteúdo do aviso.',

  'policy.2026-12.8.youth.title': 'E os dados de crianças e adolescentes?',
  'policy.2026-12.8.youth.p1':
    'O Jovem só entra com o consentimento de um Dono ou Adulto da família. Esse consentimento pode ser revogado a qualquer momento.',
  'policy.2026-12.8.youth.p2': 'O Jovem vê só a própria carteira, não as contas dos adultos.',
  'policy.2026-12.8.youth.p3':
    'O melhor interesse do Jovem orienta as decisões do app (LGPD, art. 14).',

  'policy.2026-12.8.partners.title': 'Com quem os dados são tratados?',
  'policy.2026-12.8.partners.intro':
    'Contamos com quatro operadores, que tratam os dados em nosso nome:',
  'policy.2026-12.8.partners.aws': 'AWS: servidores em São Paulo, no Brasil.',
  'policy.2026-12.8.partners.cloudflare':
    'Cloudflare: entrega do site, DNS e encaminhamento de e-mail.',
  'policy.2026-12.8.partners.google': 'Google: o login com a sua conta Google.',
  'policy.2026-12.8.partners.asaas':
    'Asaas: o pagamento do plano Família Fundadora e a nota fiscal. Na página dele, quem paga informa CPF, nome, e-mail e, se for o caso, o cartão. Esses dados ficam no Asaas, pelas regras dele: o Liberdade não pede nem guarda esses dados.',
  'policy.2026-12.8.partners.transfer':
    'A Cloudflare e o Google podem tratar dados fora do Brasil. Essa transferência internacional acontece por eles, como operadores (LGPD, art. 33).',
  'policy.2026-12.8.partners.feira':
    'Na Feira, o texto que você digita na busca de endereço é enviado pelo nosso servidor ao serviço Nominatim, da OpenStreetMap Foundation, no Reino Unido. Só depois que você toca para ver, o mapa vem do Google e a publicação do Instagram vem da Meta, nos Estados Unidos. Eles passam a receber o endereço de IP do seu aparelho.',

  'policy.2026-12.8.retention.title': 'Por quanto tempo guardamos?',
  'policy.2026-12.8.retention.intro':
    'Guardamos os dados enquanto a sua conta existir. Depois, estes são os prazos:',
  'policy.2026-12.8.retention.deletion':
    'Conta ou família excluída: 30 dias de carência, para você mudar de ideia. Depois disso, apagamos tudo de vez, menos os pedidos de compra e o registro dos avisos de pagamento. Se a conta de quem comprou for excluída, os pedidos perdem a ligação com essa pessoa; se a família for excluída, perdem a ligação com ela. Eles ficam guardados pelos prazos dos próximos itens.',
  'policy.2026-12.8.retention.paidOrders':
    'Pedido pago: 5 anos depois do pagamento, por obrigação fiscal, mesmo que a família seja excluída antes. Na exclusão da família, o pedido perde a ligação com ela; na exclusão da conta de quem comprou, perde a ligação com essa pessoa. Nos dois casos, ficam o produto, o valor, as datas, o estado e os códigos do Asaas.',
  'policy.2026-12.8.retention.unpaidOrders': 'Pedido nunca pago (cancelado ou vencido): 180 dias.',
  'policy.2026-12.8.retention.plan': 'Plano da família: enquanto a família existir.',
  'policy.2026-12.8.retention.webhooks':
    'Registro dos avisos de pagamento, sem o conteúdo: 180 dias.',
  'policy.2026-12.8.retention.payer':
    'CPF, nome, e-mail e cartão de quem paga: ficam só no Asaas, pelos prazos das regras dele.',
  'policy.2026-12.8.retention.transaction':
    'Lançamento excluído: apagado de vez após 30 dias. O que uma recorrência fez e foi excluído ou pulado espera também até o segundo mês depois da data prevista, para não ser criado de novo.',
  'policy.2026-12.8.retention.invitations': 'Convites usados ou vencidos: apagados após 90 dias.',
  'policy.2026-12.8.retention.trail': 'Trilha de atividade: 12 meses.',
  'policy.2026-12.8.retention.backups':
    'Cópias de segurança do banco: somem em até 7 dias. O apagamento definitivo alcança as cópias nesse prazo.',
  'policy.2026-12.8.retention.logs':
    'Registros técnicos do servidor: até 30 dias, sem dados financeiros.',

  'policy.2026-12.8.rights.title': 'Quais são os seus direitos e como usá-los?',
  'policy.2026-12.8.rights.intro': 'Pela LGPD (art. 18), você pode:',
  'policy.2026-12.8.rights.export':
    'Baixar os seus dados e excluir a sua conta, em Mais, Privacidade. O arquivo da família traz também os pedidos de compra (produto, valor, datas e estado) e o plano atual.',
  'policy.2026-12.8.rights.correct': 'Corrigir os seus dados no próprio app.',
  'policy.2026-12.8.rights.revoke': 'Revogar o consentimento do Jovem, em Mais, Privacidade.',
  'policy.2026-12.8.rights.other':
    'Fazer qualquer outro pedido por e-mail, para {email}, inclusive sobre os dados de pagamento que ficam no Asaas. Respondemos em até 15 dias.',

  'policy.2026-12.8.security.title': 'Como protegemos os dados?',
  'policy.2026-12.8.security.https': 'Todo o tráfego usa HTTPS.',
  'policy.2026-12.8.security.database': 'O banco de dados fica em São Paulo e é criptografado.',
  'policy.2026-12.8.security.passwordless':
    'Não existe senha no Liberdade: você entra com o Google ou com uma passkey.',
  'policy.2026-12.8.security.payment':
    'O pagamento acontece na página segura do Asaas, e os dados do cartão nunca passam pelo Liberdade.',
  'policy.2026-12.8.security.leastPrivilege':
    'Cada parte do sistema tem só as permissões de que precisa (menor privilégio).',

  'policy.2026-12.8.changes.title': 'E se esta política mudar?',
  'policy.2026-12.8.changes.p1': 'A versão e a data ficam no topo desta página.',
  'policy.2026-12.8.changes.p2':
    'Quando a mudança for importante, o app pede o seu aceite de novo antes de você continuar. Ajustes menores aparecem como um aviso no app.',

  'policy.2026-12.8.feira.title': 'E a Feira, os mercados perto de você?',
  'policy.2026-12.8.feira.intro':
    'A Feira só funciona na família que a ligou, e mostra mercados do OpenStreetMap e os que a própria família cadastra. Veja o que acontece com os dados dela:',
  'policy.2026-12.8.feira.location':
    'Localização: o navegador só usa a sua posição se você deixar. A posição precisa não sai do seu aparelho; o servidor recebe só a região, de cerca de 1 km.',
  'policy.2026-12.8.feira.home':
    'Endereço da família: ele vira só um ponto aproximado (cerca de 110 m) e um rótulo que você escolhe, como "Casa". Não guardamos o endereço escrito.',
  'policy.2026-12.8.feira.search':
    'Busca de endereço: o texto que você digita vai ao OpenStreetMap (Nominatim), sem nenhum dado da sua família. Os mercados vêm de um extrato público do OpenStreetMap.',
  'policy.2026-12.8.feira.embeds':
    'Mapa e Instagram: são do Google e da Meta, só carregam quando você toca e podem gravar cookies no seu navegador.',
  'policy.2026-12.8.feira.receipt':
    'Nota fiscal: ao registrar uma nota, o app lê o QR no aparelho e guarda só preços, mercado e data, nunca o CPF nem a chave da nota.',
  'policy.2026-12.8.feira.family':
    'Os mercados da família, os links que ela guardou (site, Instagram e encarte) e o ponto do endereço entram no arquivo de dados da família e são apagados junto com ela.',
} as const

export const privacy2026128: LegalText = {
  updatedAt: '2 de janeiro de 2027',
  intro: 'policy.2026-12.8.intro',
  sections: [
    {
      title: 'policy.2026-12.8.who.title',
      blocks: [{ p: 'policy.2026-12.8.who.p1' }, { p: 'policy.2026-12.8.who.p2' }],
    },
    {
      title: 'policy.2026-12.8.data.title',
      blocks: [
        { p: 'policy.2026-12.8.data.intro' },
        {
          list: [
            'policy.2026-12.8.data.name',
            'policy.2026-12.8.data.email',
            'policy.2026-12.8.data.passkey',
            'policy.2026-12.8.data.ledger',
            'policy.2026-12.8.data.planning',
            'policy.2026-12.8.data.learn',
            'policy.2026-12.8.data.builder',
            'policy.2026-12.8.data.trail',
            'policy.2026-12.8.data.consents',
            'policy.2026-12.8.data.plan',
            'policy.2026-12.8.data.orders',
            'policy.2026-12.8.data.webhooks',
          ],
        },
        { p: 'policy.2026-12.8.data.payer' },
        { p: 'policy.2026-12.8.data.cookie' },
        { p: 'policy.2026-12.8.data.public' },
        { p: 'policy.2026-12.8.data.import' },
      ],
    },
    {
      title: 'policy.2026-12.8.feira.title',
      blocks: [
        { p: 'policy.2026-12.8.feira.intro' },
        {
          list: [
            'policy.2026-12.8.feira.location',
            'policy.2026-12.8.feira.home',
            'policy.2026-12.8.feira.search',
            'policy.2026-12.8.feira.embeds',
            'policy.2026-12.8.feira.receipt',
          ],
        },
        { p: 'policy.2026-12.8.feira.family' },
      ],
    },
    {
      title: 'policy.2026-12.8.basis.title',
      blocks: [
        { p: 'policy.2026-12.8.basis.intro' },
        {
          list: [
            'policy.2026-12.8.basis.contract',
            'policy.2026-12.8.basis.consent',
            'policy.2026-12.8.basis.legal',
            'policy.2026-12.8.basis.legitimate',
          ],
        },
      ],
    },
    {
      title: 'policy.2026-12.8.youth.title',
      blocks: [
        { p: 'policy.2026-12.8.youth.p1' },
        { p: 'policy.2026-12.8.youth.p2' },
        { p: 'policy.2026-12.8.youth.p3' },
      ],
    },
    {
      title: 'policy.2026-12.8.partners.title',
      blocks: [
        { p: 'policy.2026-12.8.partners.intro' },
        {
          list: [
            'policy.2026-12.8.partners.aws',
            'policy.2026-12.8.partners.cloudflare',
            'policy.2026-12.8.partners.google',
            'policy.2026-12.8.partners.asaas',
          ],
        },
        { p: 'policy.2026-12.8.partners.transfer' },
        { p: 'policy.2026-12.8.partners.feira' },
      ],
    },
    {
      title: 'policy.2026-12.8.retention.title',
      blocks: [
        { p: 'policy.2026-12.8.retention.intro' },
        {
          list: [
            'policy.2026-12.8.retention.deletion',
            'policy.2026-12.8.retention.paidOrders',
            'policy.2026-12.8.retention.unpaidOrders',
            'policy.2026-12.8.retention.plan',
            'policy.2026-12.8.retention.webhooks',
            'policy.2026-12.8.retention.payer',
            'policy.2026-12.8.retention.transaction',
            'policy.2026-12.8.retention.invitations',
            'policy.2026-12.8.retention.trail',
            'policy.2026-12.8.retention.backups',
            'policy.2026-12.8.retention.logs',
          ],
        },
      ],
    },
    {
      title: 'policy.2026-12.8.rights.title',
      blocks: [
        { p: 'policy.2026-12.8.rights.intro' },
        {
          list: [
            'policy.2026-12.8.rights.export',
            'policy.2026-12.8.rights.correct',
            'policy.2026-12.8.rights.revoke',
            'policy.2026-12.8.rights.other',
          ],
        },
      ],
    },
    {
      title: 'policy.2026-12.8.security.title',
      blocks: [
        {
          list: [
            'policy.2026-12.8.security.https',
            'policy.2026-12.8.security.database',
            'policy.2026-12.8.security.passwordless',
            'policy.2026-12.8.security.payment',
            'policy.2026-12.8.security.leastPrivilege',
          ],
        },
      ],
    },
    {
      title: 'policy.2026-12.8.changes.title',
      blocks: [{ p: 'policy.2026-12.8.changes.p1' }, { p: 'policy.2026-12.8.changes.p2' }],
    },
  ],
}
