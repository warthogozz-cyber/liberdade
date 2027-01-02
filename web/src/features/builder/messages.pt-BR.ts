/**
 * Copy for the Construtor (builder) module. Loads on demand with `/mais/construtor/*` and `MorePage`.
 * Zero LOSS words (no "restaurar", "restante", "falta", "perder") and zero commercial CVM advice.
 */
export const builderMessages = {
  'builder.nav': 'Construtor',
  'builder.hub.title': 'Construtor',
  'builder.hub.subtitle':
    'Monte quadros e tabelas com fórmulas simples para organizar contas da família.',
  'builder.hub.newBlank': 'Novo quadro em branco',
  'builder.hub.openTemplates': 'Ver modelos prontos',
  'builder.hub.activeHeading': 'Quadros ativos',
  'builder.hub.archivedHeading': 'Quadros arquivados',
  'builder.hub.empty':
    'Nenhum quadro ativo ainda. Comece de um modelo pronto ou crie um em branco.',
  'builder.hub.quota': '{active} de {limit} quadros ativos no plano gratuito',
  'builder.hub.quotaReached':
    'Limite de {limit} quadros ativos no plano gratuito atingido. Arquive um quadro ou veja o plano Família.',
  'builder.hub.seePlan': 'Ver plano Família',
  'builder.hub.formulasHintTitle': 'Fórmulas pelo nome',
  'builder.hub.formulasHintBody':
    'Use nomes claros e funções em português como SOMA, MEDIA, SE e SEERRO.',
  'builder.hub.open': 'Abrir',
  'builder.hub.duplicate': 'Duplicar',
  'builder.hub.archive': 'Arquivar',
  'builder.hub.unarchive': 'Reativar',
  'builder.hub.delete': 'Excluir',
  'builder.hub.deleteTitle': 'Excluir quadro?',
  'builder.hub.deleteBody': 'Este quadro será removido permanentemente da família.',
  'builder.hub.deleteConfirm': 'Excluir quadro',
  'builder.hub.cancel': 'Cancelar',
  'builder.hub.meta': '{variables} variáveis · {tables} tabelas · {summaries} resumos',
  'builder.hub.hasErrors': 'Com ajustes pendentes nas fórmulas',
  'builder.hub.loadFailed': 'Não deu para carregar os quadros. Tente de novo.',

  'builder.templates.title': 'Modelos prontos',
  'builder.templates.subtitle':
    'Escolha um modelo com exemplos editáveis para começar mais rápido.',
  'builder.templates.back': 'Voltar para o Construtor',
  'builder.templates.use': 'Usar modelo',
  'builder.templates.educationalBadge': 'Uso educativo',
  'builder.templates.loadFailed': 'Não deu para carregar os modelos. Tente de novo.',

  'builder.board.back': 'Voltar para o Construtor',
  'builder.board.titleLabel': 'Título do quadro',
  'builder.board.save': 'Salvar',
  'builder.board.saving': 'Salvando...',
  'builder.board.saved': 'Alterações salvas.',
  'builder.board.saveFailed': 'Não deu para salvar o quadro. Tente de novo.',
  'builder.board.loadFailed': 'Não deu para abrir este quadro. Tente de novo.',
  'builder.board.offlineNotice':
    'Sem conexão. Suas alterações continuam na tela e podem ser salvas quando o sinal voltar.',
  'builder.board.conflictNotice': 'Este quadro mudou em outro aparelho.',
  'builder.board.reloadCurrent': 'Recarregar versão atual',
  'builder.board.whatIfBanner':
    'Modo simulação — suas alterações ficam só neste aparelho e não mudam o quadro da família.',
  'builder.board.resetWhatIf': 'Voltar aos valores da família',
  'builder.board.disclaimer':
    'Este quadro serve apenas para simulação e organização da família. Não é recomendação financeira.',
  'builder.board.summariesHeading': 'Resumos',
  'builder.board.variablesHeading': 'Variáveis',
  'builder.board.tablesHeading': 'Tabelas',
  'builder.board.addVariable': 'Adicionar variável',
  'builder.board.addRow': 'Adicionar linha',
  'builder.board.removeRow': 'Remover linha',
  'builder.board.removeVariable': 'Remover variável',
  'builder.board.editFormula': 'Editar fórmula',
  'builder.board.emptyVariables': 'Nenhuma variável neste quadro.',
  'builder.board.emptySummaries': 'Nenhum resumo neste quadro.',
  'builder.board.emptyRows': 'Nenhuma linha nesta tabela.',

  'builder.formula.title': 'Editor de fórmula',
  'builder.formula.label': 'Fórmula',
  'builder.formula.namesHeading': 'Nomes disponíveis',
  'builder.formula.functionsHeading': 'Funções',
  'builder.formula.previewLabel': 'Prévia',
  'builder.formula.apply': 'Aplicar fórmula',
  'builder.formula.close': 'Fechar',

  'builder.error.DIV_ZERO': 'Divisão por zero',
  'builder.error.CYCLE': 'Dependência circular',
  'builder.error.SYNTAX_ERROR': 'Fórmula com erro de escrita',
  'builder.error.UNKNOWN_REF': 'Nome não encontrado',
  'builder.error.TYPE_ERROR': 'Tipo de valor incompatível',
  'builder.error.ARITY_ERROR': 'Quantidade de argumentos incorreta',
  'builder.error.DOMAIN_ERROR': 'Valor fora do domínio matemático',
  'builder.error.OVERFLOW': 'Número acima do limite suportado',
  'builder.error.LIMIT_EXCEEDED': 'Fórmula acima do limite de cálculo',
  'builder.error.DISCONNECTED_BINDING': 'Valor conectado indisponível',
} as const
