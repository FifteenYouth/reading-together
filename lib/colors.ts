export interface LampColor {
  id: string;
  label: string;
  hex: string;
  lightHex: string;
}

export const LAMP_COLORS: LampColor[] = [
  { id: "maple", label: "枫红", hex: "#E0745A", lightHex: "#C85038" },
  { id: "lamp", label: "灯黄", hex: "#EBBE74", lightHex: "#B88424" },
  { id: "pine", label: "松绿", hex: "#79B496", lightHex: "#3E7F61" },
  { id: "indigo", label: "霁青", hex: "#6DA7C9", lightHex: "#2E6F95" },
  { id: "plum", label: "暮紫", hex: "#A88BC4", lightHex: "#745496" },
  { id: "rose", label: "胭脂", hex: "#D48096", lightHex: "#AE4F69" },
];

export function resolveColorHex(color: string | null | undefined, accentColor?: string | null): string {
  if (accentColor && /^#[0-9a-fA-F]{6}$/.test(accentColor)) return accentColor;
  const found = LAMP_COLORS.find((c) => c.id === color);
  return found ? found.hex : LAMP_COLORS[0].hex;
}

export function resolveColorId(accentColor?: string | null, fallback?: string | null): string {
  if (accentColor) {
    const byHex = LAMP_COLORS.find((c) => c.hex.toLowerCase() === accentColor.toLowerCase());
    if (byHex) return byHex.id;
  }
  if (fallback && LAMP_COLORS.some((c) => c.id === fallback)) return fallback;
  return "maple";
}
