import {useEffect, useRef, type PointerEvent as ReactPointerEvent, type ReactNode} from 'react';

import styles from './styles.module.css';

/**
 * トップページのスマートカード。
 * 同じカードの色違い（紺とシルバー）2枚が重なって浮かび、それぞれゆっくり揺れる。
 * ドラッグすると2枚がいっしょに回り、離すと惰性で少し回ってから元の向きに戻る。
 * three.js などは使わず、CSS の 3D 変形とアニメーションだけで描いている。
 */

type Variant = 'navy' | 'silver';

function Chip({id}: {id: string}): ReactNode {
  return (
    <svg className={styles.chip} viewBox="0 0 60 46">
      <defs>
        <linearGradient id={id} x1="0" y1="0" x2="1" y2="1">
          <stop offset="0" stopColor="#f1d98a" />
          <stop offset="0.55" stopColor="#d9b44a" />
          <stop offset="1" stopColor="#b8902a" />
        </linearGradient>
      </defs>
      <rect x="0.5" y="0.5" width="59" height="45" rx="8" fill={`url(#${id})`} />
      <g fill="none" stroke="#9c7a22" strokeWidth="1" opacity="0.8">
        <path d="M0.5 15.5h17M0.5 30.5h17M42.5 15.5h17M42.5 30.5h17" />
        <path d="M17.5 0.5v45M42.5 0.5v45" />
        <rect x="17.5" y="10.5" width="25" height="25" rx="5" />
      </g>
    </svg>
  );
}

function Card({variant}: {variant: Variant}): ReactNode {
  return (
    <div className={`${styles.card} ${styles[variant]}`}>
      {/* 厚み */}
      {[-2, -1, 0, 1, 2].map((z) => (
        <div key={z} className={styles.edge} style={{transform: `translateZ(${z * 0.7}px)`}} />
      ))}
      <div className={styles.back} />
      <div className={styles.front}>
        <span className={styles.wordmark}>Java Card</span>
        <Chip id={`sc3dChip-${variant}`} />
        <svg className={styles.contactless} viewBox="0 0 24 30">
          <g fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round">
            <path d="M4 10.5a6.5 6.5 0 0 1 0 9" />
            <path d="M9.5 6.5a12.5 12.5 0 0 1 0 17" />
            <path d="M15 2.5a18.5 18.5 0 0 1 0 25" />
          </g>
        </svg>
      </div>
    </div>
  );
}

function Sparkle({className}: {className: string}): ReactNode {
  return (
    <svg className={`${styles.sparkle} ${className}`} viewBox="0 0 24 24">
      <path d="M12 0C12.9 7.6 16.4 11.1 24 12 16.4 12.9 12.9 16.4 12 24 11.1 16.4 7.6 12.9 0 12 7.6 11.1 11.1 7.6 12 0Z" />
    </svg>
  );
}

type Spin = {
  rx: number;
  ry: number;
  vx: number;
  vy: number;
  dragging: boolean;
  pointerId: number | null;
  lastX: number;
  lastY: number;
};

const SPEED = 0.45; // ドラッグ量(px)に対する回転量(度)

/** いちばん近い1回転の倍数（元の向き） */
const home = (deg: number) => Math.round(deg / 360) * 360;

export default function SmartCard3D(): ReactNode {
  const backRef = useRef<HTMLDivElement>(null);
  const frontRef = useRef<HTMLDivElement>(null);
  const spin = useRef<Spin>({rx: 0, ry: 0, vx: 0, vy: 0, dragging: false, pointerId: null, lastX: 0, lastY: 0});

  useEffect(() => {
    let raf = 0;
    const tick = () => {
      const s = spin.current;
      if (!s.dragging) {
        // 惰性
        s.rx += s.vx;
        s.ry += s.vy;
        s.vx *= 0.93;
        s.vy *= 0.93;
        // 勢いが落ちたら、元の向きへ戻る
        if (Math.hypot(s.vx, s.vy) < 1.5) {
          s.rx += (home(s.rx) - s.rx) * 0.06;
          s.ry += (home(s.ry) - s.ry) * 0.06;
        }
      }
      const t = `rotateX(${s.rx}deg) rotateY(${s.ry}deg)`;
      if (backRef.current) backRef.current.style.transform = t;
      if (frontRef.current) frontRef.current.style.transform = t;
      raf = requestAnimationFrame(tick);
    };
    raf = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(raf);
  }, []);

  const onPointerDown = (e: ReactPointerEvent<HTMLDivElement>) => {
    if (e.button !== 0) return;
    const s = spin.current;
    s.dragging = true;
    s.pointerId = e.pointerId;
    s.lastX = e.clientX;
    s.lastY = e.clientY;
    s.vx = s.vy = 0;
    e.currentTarget.setPointerCapture(e.pointerId);
  };

  const onPointerMove = (e: ReactPointerEvent<HTMLDivElement>) => {
    const s = spin.current;
    if (!s.dragging || e.pointerId !== s.pointerId) return;
    const dx = e.clientX - s.lastX;
    const dy = e.clientY - s.lastY;
    s.lastX = e.clientX;
    s.lastY = e.clientY;
    s.ry += dx * SPEED;
    s.rx -= dy * SPEED;
    s.vy = dx * SPEED;
    s.vx = -dy * SPEED;
  };

  const onPointerUp = (e: ReactPointerEvent<HTMLDivElement>) => {
    const s = spin.current;
    if (e.pointerId !== s.pointerId) return;
    s.dragging = false;
    s.pointerId = null;
  };

  return (
    <div
      className={styles.stage}
      aria-hidden="true"
      onPointerDown={onPointerDown}
      onPointerMove={onPointerMove}
      onPointerUp={onPointerUp}
      onPointerCancel={onPointerUp}>
      {/* 背後を通る細い線 */}
      <svg className={styles.swoosh} viewBox="0 0 600 440" preserveAspectRatio="xMidYMid meet">
        <path d="M70 40C4 190 70 428 280 432S566 352 584 184" />
      </svg>

      <div className={`${styles.pos} ${styles.posBack}`}>
        <div className={`${styles.floater} ${styles.floaterBack}`}>
          <div ref={backRef} className={styles.spin}>
            <Card variant="silver" />
          </div>
        </div>
      </div>
      <div className={`${styles.pos} ${styles.posFront}`}>
        <div className={styles.floater}>
          <div ref={frontRef} className={styles.spin}>
            <Card variant="navy" />
          </div>
        </div>
      </div>
      <div className={styles.shadow} />

      {/* 小さな飾り */}
      <Sparkle className={styles.s1} />
      <Sparkle className={styles.s2} />
      <Sparkle className={styles.s3} />
      <span className={`${styles.shape} ${styles.ring}`} />
      <span className={`${styles.shape} ${styles.plus}`} />
      <svg className={`${styles.shape} ${styles.tri}`} viewBox="0 0 20 18">
        <path d="M10 1.5 18.5 16.5H1.5Z" />
      </svg>
    </div>
  );
}
