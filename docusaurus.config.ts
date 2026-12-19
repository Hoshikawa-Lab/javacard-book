import {themes as prismThemes} from 'prism-react-renderer';
import type {Config} from '@docusaurus/types';
import type * as Preset from '@docusaurus/preset-classic';

const config: Config = {
  title: 'Java Card実践入門',
  tagline: 'スマートカードとJava Cardを、手を動かして学ぶ日本語ドキュメント',
  favicon: 'img/favicon.ico',

  future: {
    v4: true,
  },

  url: 'https://hoshikawa-lab.github.io',
  baseUrl: '/javacard-book/',
  organizationName: 'Hoshikawa-Lab',
  projectName: 'javacard-book',
  trailingSlash: false,

  onBrokenLinks: 'throw',

  i18n: {
    defaultLocale: 'ja',
    locales: ['ja'],
  },

  markdown: {
    // 脚注の見出しと戻るリンクを日本語にする
    remarkRehypeOptions: {
      footnoteLabel: '注',
      footnoteBackLabel: '本文に戻る',
    },
  },

  presets: [
    [
      'classic',
      {
        docs: {
          sidebarPath: './sidebars.ts',
          editUrl: 'https://github.com/Hoshikawa-Lab/javacard-book/tree/main/',
          showLastUpdateTime: true,
        },
        blog: false,
        sitemap: {
          // サイト内検索の結果ページは、検索エンジンに載せる必要がないため外す
          ignorePatterns: ['/javacard-book/search'],
        },
        theme: {
          customCss: [
            './node_modules/@fontsource-variable/noto-sans-jp/index.css',
            './src/css/custom.css',
          ],
        },
      } satisfies Preset.Options,
    ],
  ],

  themes: [
    [
      '@easyops-cn/docusaurus-search-local',
      {
        hashed: true,
        language: ['ja', 'en'],
        indexBlog: false,
        docsRouteBasePath: '/docs',
      },
    ],
  ],

  themeConfig: {
    // SNSでリンクを共有したときに表示される画像（1200×630）
    image: 'img/social-card.png',
    colorMode: {
      respectPrefersColorScheme: true,
    },
    navbar: {
      title: 'Java Card実践入門',
      logo: {
        alt: 'Java Card実践入門',
        src: 'img/logo.svg',
        srcDark: 'img/logo-dark.svg',
      },
      items: [
        {
          type: 'docSidebar',
          sidebarId: 'bookSidebar',
          position: 'left',
          label: '本編',
        },
        {
          href: 'https://github.com/Hoshikawa-Lab/javacard-book',
          label: 'GitHub',
          position: 'right',
        },
      ],
    },
    footer: {
      style: 'dark',
      links: [
        {
          title: 'ドキュメント',
          items: [{label: 'はじめに', to: '/docs/intro'}],
        },
        {
          title: 'リンク',
          items: [
            {label: 'GitHub', href: 'https://github.com/Hoshikawa-Lab/javacard-book'},
          ],
        },
      ],
      copyright: `本文 © ${new Date().getFullYear()} Lejora All Rights Reserved. / サンプルコードは MIT License. Built with Docusaurus.`,
    },
    prism: {
      theme: prismThemes.github,
      darkTheme: prismThemes.dracula,
      additionalLanguages: ['java', 'python', 'bash'],
    },
  } satisfies Preset.ThemeConfig,
};

export default config;
