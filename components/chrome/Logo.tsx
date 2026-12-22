export function LogoMark({ size = 34 }: { size?: number }) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 40 40"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      aria-hidden="true"
      className="logo-mark"
    >
      <rect x="2" y="2" width="36" height="36" rx="9" fill="currentColor" fillOpacity="0.06" stroke="currentColor" strokeOpacity="0.24" strokeWidth="1" />
      {/* Open book curving into a river */}
      <path
        d="M8.5 24.5C12.8 21.8 16.5 22.4 20 25.5C23.5 22.4 27.2 21.8 31.5 24.5"
        stroke="currentColor"
        strokeWidth="1.6"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
      <path
        d="M10.5 28.5C14.2 26.6 17.2 27.1 20 29.5C22.8 27.1 25.8 26.6 29.5 28.5"
        stroke="currentColor"
        strokeOpacity="0.55"
        strokeWidth="1.15"
        strokeLinecap="round"
      />
      {/* Spine center line */}
      <path d="M20 25.5V29.5" stroke="currentColor" strokeOpacity="0.45" strokeWidth="1" strokeLinecap="round" />
      {/* Two glowing lamps on opposite banks */}
      <circle cx="13.5" cy="14.5" r="5" fill="#E0745A" fillOpacity="0.22" />
      <circle cx="13.5" cy="14.5" r="2.6" fill="#E0745A" />
      <circle cx="26.5" cy="12.5" r="5.2" fill="#EBBE74" fillOpacity="0.24" />
      <circle cx="26.5" cy="12.5" r="2.6" fill="#EBBE74" />
      {/* Subtle reflection dots */}
      <circle cx="13.5" cy="19.5" r="0.9" fill="#E0745A" fillOpacity="0.5" />
      <circle cx="26.5" cy="18.2" r="0.9" fill="#EBBE74" fillOpacity="0.5" />
    </svg>
  );
}
