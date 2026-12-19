import type {ReactNode} from 'react';
import Link from '@docusaurus/Link';
import useDocusaurusContext from '@docusaurus/useDocusaurusContext';
import Layout from '@theme/Layout';
import Heading from '@theme/Heading';

import SmartCard3D from '@site/src/components/SmartCard3D';
import styles from './index.module.css';

const CHAPTERS = [
  {
    no: 1,
    title: 'スマートカードの世界',
    desc: '接触型・非接触型カードの違いと、身近なカードの中身を知る',
    to: '/docs/category/1-スマートカードの世界',
  },
  {
    no: 2,
    title: 'APDUで話しかける',
    desc: 'PCからカードにコマンドを送り、応答を読む',
    to: '/docs/category/2-apduで話しかける',
  },
  {
    no: 3,
    title: 'Java Cardの仕組み',
    desc: 'カードの中でJavaがどう動いているかを理解する',
    to: '/docs/category/3-java-cardの仕組み',
  },
  {
    no: 4,
    title: 'はじめてのアプレット',
    desc: 'Hello Worldアプレットを書き、シミュレータで動かす',
    to: '/docs/category/4-はじめてのアプレット',
  },
];

export default function Home(): ReactNode {
  const {siteConfig} = useDocusaurusContext();
  return (
    <Layout title={siteConfig.title} description={siteConfig.tagline}>
      <header className={styles.hero}>
        <div className={styles.heroInner}>
          <div className={styles.heroText}>
            <Heading as="h1" className={styles.title}>
              <span className={styles.titleAccent}>Java Card</span>
              <span className={styles.titleMain}>
                実践入門
                <svg className={styles.underline} viewBox="0 0 240 16" preserveAspectRatio="none" aria-hidden="true">
                  <path d="M3 12C62 3 168 2 237 9" />
                </svg>
              </span>
            </Heading>
            <p className={styles.tagline}>{siteConfig.tagline}</p>
            <Link className={styles.startBtn} to="/docs/intro">
              読みはじめる
            </Link>
          </div>
          <div className={styles.heroCard}>
            <SmartCard3D />
          </div>
        </div>
      </header>

      <main className={styles.chapters}>
        <div className="container">
          <Heading as="h2" className={styles.chaptersTitle}>
            学べること
          </Heading>
          <div className={styles.chapterGrid}>
            {CHAPTERS.map((c) => (
              <Link key={c.no} to={c.to} className={styles.chapterCard}>
                <span className={styles.chapterNo}>第{c.no}章</span>
                <span className={styles.chapterTitle}>{c.title}</span>
                <span className={styles.chapterDesc}>{c.desc}</span>
              </Link>
            ))}
          </div>
        </div>
      </main>
    </Layout>
  );
}
