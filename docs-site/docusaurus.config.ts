import type {Config} from '@docusaurus/types';

const repository = 'https://github.com/jonatadev/BoletoPaymentLab';

const config: Config = {
  title: 'Boleto Payment Lab',
  tagline: 'Documentação técnica do laboratório educacional de boletos',
  url: 'https://jonatadev.github.io',
  baseUrl: '/BoletoPaymentLab/',
  organizationName: 'jonatadev',
  projectName: 'BoletoPaymentLab',
  favicon: 'img/favicon.png',
  trailingSlash: false,
  noIndex: false,
  clientModules: ['./src/mermaid-transitions.js'],
  onBrokenLinks: 'throw',
  onBrokenAnchors: 'throw',
  i18n: {
    defaultLocale: 'pt-BR',
    locales: ['pt-BR'],
  },
  markdown: {
    mermaid: true,
    hooks: {onBrokenMarkdownLinks: 'throw'},
  },
  themes: [
    '@docusaurus/theme-mermaid',
    [
      '@easyops-cn/docusaurus-search-local',
      {
        language: 'pt',
        docsRouteBasePath: '/',
        indexBlog: false,
        hashed: true,
        forceIgnoreNoIndex: true,
      },
    ],
  ],
  presets: [
    [
      'classic',
      {
        docs: {
          routeBasePath: '/',
          sidebarPath: './sidebars.ts',
          editUrl: `${repository}/edit/main/docs-site/`,
          showLastUpdateTime: true,
        },
        blog: false,
        theme: {customCss: './src/css/custom.css'},
      },
    ],
  ],
  themeConfig: {
    image: 'img/social-card.png',
    colorMode: {respectPrefersColorScheme: true},
    prism: {additionalLanguages: ['bash', 'http', 'java', 'json', 'powershell', 'sql']},
    navbar: {
      style: 'dark',
      title: 'Boleto Payment Lab',
      items: [
        {to: '/inicio/executar', label: 'Começar', position: 'left'},
        {to: '/arquitetura/explorador', label: 'Explorador', position: 'left'},
        {to: '/referencia/api', label: 'API REST', position: 'left'},
        {to: '/operacao/observabilidade', label: 'Operação', position: 'left'},
        {to: '/roadmap', label: 'Roadmap', position: 'right'},
        {href: repository, label: 'GitHub', position: 'right'},
      ],
    },
    footer: {
      style: 'dark',
      links: [
        {
          title: 'Documentação',
          items: [
            {label: 'Visão geral', to: '/'},
            {label: 'Executar o laboratório', to: '/inicio/executar'},
            {label: 'Decisões arquiteturais', to: '/decisoes'},
          ],
        },
        {
          title: 'Projeto',
          items: [
            {label: 'Repositório no GitHub', href: repository},
            {label: 'Especificações', href: `${repository}/tree/main/specs`},
            {label: 'Roadmap', to: '/roadmap'},
          ],
        },
      ],
      copyright: 'Boleto Payment Lab · Laboratório educacional',
    },
  },
};

export default config;
