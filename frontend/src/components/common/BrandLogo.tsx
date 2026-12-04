import { useTheme } from '../../hooks/useTheme';

interface BrandLogoProps {
  variant?: 'full' | 'icon';
  className?: string;
}

export function BrandLogo({ variant = 'full', className = '' }: BrandLogoProps) {
  const { theme } = useTheme();

  if (variant === 'icon') {
    return (
      <img
        src="/branding/procureflow-icon.svg"
        alt="ProcureFlow"
        className={`h-8 w-8 shrink-0 ${className}`}
      />
    );
  }

  const src =
    theme === 'dark'
      ? '/branding/procureflow-logo-dark.svg'
      : '/branding/procureflow-logo-light.svg';

  return (
    <img
      src={src}
      alt="ProcureFlow"
      className={`h-8 w-auto shrink-0 ${className}`}
    />
  );
}
