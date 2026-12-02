/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  darkMode: 'media',
  theme: {
    extend: {
      colors: {
        bg: 'var(--background)',
        surface: 'var(--surface)',
        'surface-variant': 'var(--surface-variant)',
        primary: 'var(--primary)',
        'primary-container': 'var(--primary-container)',
        'on-primary': 'var(--on-primary)',
        secondary: 'var(--secondary)',
        accent: 'var(--accent)',
        fg: 'var(--foreground)',
        'muted-fg': 'var(--muted-foreground)',
        border: 'var(--border)',
        'status-placed': '#2E7D32',
        'status-shelter': '#C98A00',
        'status-foster': '#1565C0',
        'status-street': '#C62828'
      },
      fontFamily: {
        display: ['Montserrat', 'system-ui', '-apple-system', 'sans-serif'],
        sans: ['Inter', 'system-ui', '-apple-system', 'sans-serif']
      }
    }
  },
  plugins: []
};
