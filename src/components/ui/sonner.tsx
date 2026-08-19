import { Toaster as Sonner } from "sonner";
import {
  BellRing,
  CircleCheckBig,
  CircleX,
  Info,
  LoaderCircle,
  TriangleAlert,
} from "lucide-react";

type ToasterProps = React.ComponentProps<typeof Sonner>;

const Toaster = ({ ...props }: ToasterProps) => {
  return (
    <Sonner
      className="toaster group"
      position="top-center"
      closeButton
      richColors
      gap={10}
      icons={{
        success: <CircleCheckBig className="h-5 w-5" />,
        error: <CircleX className="h-5 w-5" />,
        warning: <TriangleAlert className="h-5 w-5" />,
        info: <Info className="h-5 w-5" />,
        loading: <LoaderCircle className="h-5 w-5 animate-spin" />,
      }}
      toastOptions={{
        duration: 4500,
        classNames: {
          toast:
            "group toast group-[.toaster]:w-[calc(100vw-24px)] group-[.toaster]:max-w-[430px] group-[.toaster]:rounded-2xl group-[.toaster]:border group-[.toaster]:border-border/70 group-[.toaster]:bg-card/95 group-[.toaster]:px-4 group-[.toaster]:py-3.5 group-[.toaster]:text-foreground group-[.toaster]:shadow-[0_18px_55px_-22px_rgba(0,0,0,0.45)] group-[.toaster]:backdrop-blur-xl",
          title:
            "group-[.toast]:text-sm group-[.toast]:font-bold group-[.toast]:leading-tight group-[.toast]:tracking-[-0.01em]",
          description:
            "group-[.toast]:mt-1 group-[.toast]:text-xs group-[.toast]:leading-relaxed group-[.toast]:text-muted-foreground",
          icon:
            "group-[.toast]:flex group-[.toast]:h-9 group-[.toast]:w-9 group-[.toast]:shrink-0 group-[.toast]:items-center group-[.toast]:justify-center group-[.toast]:rounded-xl group-[.toast]:bg-primary/10 group-[.toast]:text-primary",
          actionButton:
            "group-[.toast]:h-8 group-[.toast]:rounded-full group-[.toast]:bg-primary group-[.toast]:px-3 group-[.toast]:text-xs group-[.toast]:font-bold group-[.toast]:text-primary-foreground group-[.toast]:shadow-sm",
          cancelButton:
            "group-[.toast]:h-8 group-[.toast]:rounded-full group-[.toast]:bg-muted group-[.toast]:px-3 group-[.toast]:text-xs group-[.toast]:font-semibold group-[.toast]:text-muted-foreground",
          closeButton:
            "group-[.toast]:border-border group-[.toast]:bg-background group-[.toast]:text-muted-foreground group-[.toast]:shadow-sm hover:group-[.toast]:bg-muted",
        },
      }}
      {...props}
    />
  );
};

export const defaultToastIcon = <BellRing className="h-5 w-5" />;
export { Toaster };
