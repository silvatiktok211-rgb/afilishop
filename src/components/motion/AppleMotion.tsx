import { motion, useReducedMotion, type HTMLMotionProps } from "framer-motion";
import type { ReactNode } from "react";

export const appleSpring = {
  type: "spring",
  stiffness: 430,
  damping: 34,
  mass: 0.72,
} as const;

export const softAppleSpring = {
  type: "spring",
  stiffness: 300,
  damping: 30,
  mass: 0.9,
} as const;

export const staggerContainer = {
  hidden: { opacity: 0 },
  show: {
    opacity: 1,
    transition: { staggerChildren: 0.045, delayChildren: 0.025 },
  },
};

export const staggerItem = {
  hidden: { opacity: 0, y: 10, scale: 0.985 },
  show: { opacity: 1, y: 0, scale: 1, transition: appleSpring },
};

export function PageMotion({
  children,
  className,
}: {
  children: ReactNode;
  className?: string;
}) {
  const reduceMotion = useReducedMotion();

  return (
    <motion.div
      className={className}
      initial={reduceMotion ? false : { opacity: 0, y: 12, scale: 0.995 }}
      animate={{ opacity: 1, y: 0, scale: 1 }}
      exit={reduceMotion ? undefined : { opacity: 0, y: -7, scale: 0.998 }}
      transition={appleSpring}
    >
      {children}
    </motion.div>
  );
}

export function Pressable({
  children,
  ...props
}: HTMLMotionProps<"button"> & { children: ReactNode }) {
  const reduceMotion = useReducedMotion();

  return (
    <motion.button
      whileTap={reduceMotion ? undefined : { scale: 0.965 }}
      whileHover={reduceMotion ? undefined : { y: -1 }}
      transition={appleSpring}
      {...props}
    >
      {children}
    </motion.button>
  );
}
