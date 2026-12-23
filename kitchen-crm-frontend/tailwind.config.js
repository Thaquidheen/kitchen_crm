/** @type {import('tailwindcss').Config} */
export default {
  content: [
    "./index.html",
    "./src/**/*.{js,ts,jsx,tsx}",
  ],
  theme: {
    extend: {
      colors: {
        // Dynamic theme colors using CSS variables
        background: {
          900: 'var(--color-background-900)',
          800: 'var(--color-background-800)',
          700: 'var(--color-background-700)',
          600: 'var(--color-background-600)',
          500: 'var(--color-background-500)',
        },
        primary: {
          900: 'var(--color-primary-900)',
          800: 'var(--color-primary-800)',
          700: 'var(--color-primary-700)',
          600: 'var(--color-primary-600)',
          500: 'var(--color-primary-500)',
          400: 'var(--color-primary-400)',
          300: 'var(--color-primary-300)',
          200: 'var(--color-primary-200)',
          100: 'var(--color-primary-100)',
        },
        accent: {
          900: 'var(--color-accent-900)',
          800: 'var(--color-accent-800)',
          700: 'var(--color-accent-700)',
          600: 'var(--color-accent-600)',
          500: 'var(--color-accent-500)',
          400: 'var(--color-accent-400)',
          300: 'var(--color-accent-300)',
          200: 'var(--color-accent-200)',
          100: 'var(--color-accent-100)',
        },
        text: {
          900: 'var(--color-text-900)',
          800: 'var(--color-text-800)',
          700: 'var(--color-text-700)',
          600: 'var(--color-text-600)',
          500: 'var(--color-text-500)',
          400: 'var(--color-text-400)',
        },
        // Semantic colors using CSS variables
        success: 'var(--color-success)',
        warning: 'var(--color-warning)',
        info: 'var(--color-info)',
        error: 'var(--color-error)',
        // Legacy colors for backward compatibility
        black: {
          // DEFAULT keeps plain `black` working (bg-black/50 backdrops): without it the shade
          // scale replaced Tailwind's black and every dimmed overlay rendered see-through.
          DEFAULT: '#000000',
          900: '#000000',
          800: '#0A0A0A',
          700: '#1A1A1A',
          600: '#2A2A2A',
          500: '#3A3A3A',
        },
        red: {
          900: '#8B0000',
          800: '#A50000',
          700: '#C41E3A',
          600: '#DC143C',
          500: '#FF0000',
          400: '#FF4444',
          300: '#FF6666',
          200: '#FF9999',
          100: '#FFCCCC',
        },
        white: {
          // DEFAULT keeps plain `white` working (text-white on red/purple buttons, switch knobs,
          // bg-white/20 icon chips): without it the shade scale replaced Tailwind's white and
          // none of those classes produced any colour.
          DEFAULT: '#FFFFFF',
          900: '#FFFFFF',
          800: '#F5F5F5',
          700: '#E5E5E5',
          600: '#D5D5D5',
          500: '#C5C5C5',
          400: '#B5B5B5',
        },
        // Purple and Indigo for theme compatibility
        purple: {
          900: 'var(--color-primary-900)',
          800: 'var(--color-primary-800)',
          700: 'var(--color-primary-700)',
          600: 'var(--color-primary-600)',
          500: 'var(--color-primary-500)',
          400: 'var(--color-primary-400)',
          300: 'var(--color-primary-300)',
          200: 'var(--color-primary-200)',
          100: 'var(--color-primary-100)',
        },
        indigo: {
          900: 'var(--color-primary-900)',
          800: 'var(--color-primary-800)',
          700: 'var(--color-primary-700)',
          600: 'var(--color-primary-600)',
          500: 'var(--color-primary-500)',
          400: 'var(--color-primary-400)',
          300: 'var(--color-primary-300)',
          200: 'var(--color-primary-200)',
          100: 'var(--color-primary-100)',
        },
        cyan: {
          900: 'var(--color-accent-900)',
          800: 'var(--color-accent-800)',
          700: 'var(--color-accent-700)',
          600: 'var(--color-accent-600)',
          500: 'var(--color-accent-500)',
          400: 'var(--color-accent-400)',
          300: 'var(--color-accent-300)',
          200: 'var(--color-accent-200)',
          100: 'var(--color-accent-100)',
        },
      },
      fontFamily: {
        sans: ['Inter', '-apple-system', 'BlinkMacSystemFont', 'Segoe UI', 'sans-serif'],
        heading: ['Poppins', 'sans-serif'],
        mono: ['Fira Code', 'Courier New', 'monospace'],
      },
      // Neutral soft shadows (the previous red-tinted set gave every shadowed
      // element a dirty red glow).
      boxShadow: {
        'sm': '0 1px 2px rgba(18, 22, 33, 0.05)',
        'md': '0 1px 3px rgba(18, 22, 33, 0.06), 0 2px 8px rgba(18, 22, 33, 0.05)',
        'lg': '0 4px 12px rgba(18, 22, 33, 0.08)',
        'xl': '0 8px 24px rgba(18, 22, 33, 0.10)',
        '2xl': '0 16px 40px rgba(18, 22, 33, 0.12)',
        'red': '0 1px 3px rgba(18, 22, 33, 0.06)',
        'red-lg': '0 4px 12px rgba(18, 22, 33, 0.08)',
        'inner': 'inset 0 2px 4px rgba(0, 0, 0, 0.15)',
      },
    },
  },
  plugins: [],
}
