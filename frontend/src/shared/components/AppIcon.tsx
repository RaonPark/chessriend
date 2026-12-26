interface AppIconProps {
  size?: number
}

const TILE = '#7a4a24' // brand
const PIECE = '#f0d9b5' // board-light

/**
 * 앱 아이콘: 호두나무 타일 위의 비숍. 라이트·다크에서 같은 색이다.
 * 직접 그린 도형이라 라이선스 고지가 필요 없다. 시안 docs/mockups/app-icon-ui.html B안.
 * 탭 아이콘(public/favicon.svg)은 작은 크기용으로 목 띠를 뺀 판이고,
 * 홈 화면 아이콘(public/apple-touch-icon.png)은 이 도형을 모서리 없이 그린 것이다.
 */
export function AppIcon({ size = 28 }: AppIconProps) {
  return (
    <svg width={size} height={size} viewBox="0 0 100 100" xmlns="http://www.w3.org/2000/svg" aria-hidden>
      <rect width="100" height="100" rx="22" fill={TILE} />
      <g transform="translate(50 50) scale(0.8) translate(-50 -47.5)">
        {/* 같은 색 2px 둥근 선으로 모서리를 굴린다 */}
        <g fill={PIECE} stroke={PIECE} strokeWidth="2" strokeLinejoin="round">
          <circle cx="50" cy="14" r="4" />
          <path d="M50 21 C59 29 67 37 67 46 C67 53 63 58 60 61 H40 C37 58 33 53 33 46 C33 37 41 29 50 21 Z" />
          <rect x="35" y="66" width="30" height="3" rx="1.5" />
          <rect x="25" y="76" width="50" height="9" rx="2" />
        </g>
        {/* 비숍의 홈 */}
        <path d="M61.5 29.5 L51 45" fill="none" stroke={TILE} strokeWidth="5" strokeLinecap="round" />
      </g>
    </svg>
  )
}
