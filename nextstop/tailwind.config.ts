import type { Config } from "tailwindcss";

const config: Config = {
  content: ["./app/**/*.{ts,tsx}", "./components/**/*.{ts,tsx}"],
  theme: {
    extend: {
      colors: {
        paper: "#FAFAF8",
        "paper-dim": "#F3F1EA",
        ink: "#20292B",
        "ink-soft": "#5A655F",
        "ink-faint": "#9AA39C",
        dai: "#2E4A45",
        "dai-deep": "#23382F",
        seal: "#C2402A",
        "seal-deep": "#A33322",
        line: "#E3E0D6",
        "map-base": "#E9EAE1",
        "map-hover": "#D9E1D6",
        ok: "#3E7C4F",
      },
      fontFamily: {
        sans: ["MiSans", "system-ui", "sans-serif"],
        serif: ["var(--font-serif-sc)", "Noto Serif SC", "serif"],
      },
      boxShadow: {
        card: "0 1px 2px rgba(32,41,43,.05), 0 16px 40px -16px rgba(32,41,43,.14)",
      },
    },
  },
  plugins: [],
};
export default config;
