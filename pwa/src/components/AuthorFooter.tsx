import React from 'react';
import { AUTHOR_NAME_UK, DEFAULT_AUTHOR_PROFILE_URL } from '../utils/authorSignature';

export interface AuthorFooterProps {
  className?: string;
  profileUrl?: string;
}

export const AuthorFooter: React.FC<AuthorFooterProps> = ({
  className = '',
  profileUrl = DEFAULT_AUTHOR_PROFILE_URL
}) => {
  const cleanUrl = profileUrl.trim();
  return (
    <footer
      data-testid="author_footer"
      className={`w-full select-none px-4 py-3 pb-[calc(0.75rem+env(safe-area-inset-bottom))] text-center text-xs text-slate-400 ${className}`}
    >
      <span>© {new Date().getFullYear()} PawGuard • Розробив </span>
      {cleanUrl ? (
        <a
          href={cleanUrl}
          target="_blank"
          rel="noopener noreferrer"
          data-testid="author_footer_link"
          className="font-medium text-slate-500 underline decoration-slate-300 underline-offset-2 transition-colors hover:text-slate-700 dark:text-slate-400 dark:decoration-slate-600 dark:hover:text-slate-200"
        >
          {AUTHOR_NAME_UK}
        </a>
      ) : (
        <span className="font-medium text-slate-500 dark:text-slate-400">{AUTHOR_NAME_UK}</span>
      )}
    </footer>
  );
};
