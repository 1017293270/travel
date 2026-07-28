// 统一动效语言：曲线与时长档位（见 DESIGN.md 第 5 节）
export const EASE: [number, number, number, number] = [0.16, 1, 0.3, 1];

export const DUR = {
  micro: 0.16,
  state: 0.28,
  page: 0.36,
  emotion: 0.8,
};

// 区块进入（whileInView）：y 24→0，stagger 60ms，只触发一次
export const staggerParent = {
  hidden: {},
  show: { transition: { staggerChildren: 0.06 } },
};

export const fadeUpChild = {
  hidden: { opacity: 0, y: 24 },
  show: { opacity: 1, y: 0, transition: { duration: 0.42, ease: EASE } },
};

export const inViewOnce = { once: true, margin: "-60px" } as const;
