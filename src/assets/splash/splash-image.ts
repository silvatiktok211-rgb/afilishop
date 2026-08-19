import part1 from "./splash-part-1";
import part2 from "./splash-part-2";
import part3 from "./splash-part-3";
import part4 from "./splash-part-4";

// Imagem AVIF otimizada e versionada no próprio repositório.
// Mantemos os dados divididos para evitar um único módulo excessivamente grande.
export const AFILISHOP_SPLASH_IMAGE =
  `data:image/avif;base64,${part1}${part2}${part3}${part4}`;
