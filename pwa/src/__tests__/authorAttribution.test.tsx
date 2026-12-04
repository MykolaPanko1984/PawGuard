import { afterEach, describe, expect, it, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { AuthorFooter } from '../components/AuthorFooter';
import {
  logAuthorSignature,
  resetAuthorSignatureForTest
} from '../utils/authorSignature';

describe('AuthorFooter and creator attribution safeguards', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    resetAuthorSignatureForTest();
  });

  it('renders subtle localized footer with safe-area bottom inset and secure external link', () => {
    render(<AuthorFooter />);
    const footer = screen.getByTestId('author_footer');
    expect(footer).toHaveTextContent(`© ${new Date().getFullYear()} PawGuard • Розробив Микола Панько`);
    expect(footer.className).toContain('pb-[calc(0.75rem+env(safe-area-inset-bottom))]');

    const link = screen.getByTestId('author_footer_link');
    expect(link).toHaveAttribute('href', 'https://www.linkedin.com/in/mykola-panko-27116797/');
    expect(link).toHaveAttribute('target', '_blank');
    expect(link).toHaveAttribute('rel', 'noopener noreferrer');
  });

  it('falls back to plain text span when profileUrl is empty', () => {
    render(<AuthorFooter profileUrl="" />);
    expect(screen.getByTestId('author_footer')).toHaveTextContent('Микола Панько');
    expect(screen.queryByTestId('author_footer_link')).not.toBeInTheDocument();
  });

  it('logs styled console signature exactly once per session without spamming', () => {
    const spy = vi.spyOn(console, 'log').mockImplementation(() => {});

    logAuthorSignature();
    logAuthorSignature();

    expect(spy).toHaveBeenCalledTimes(1);
    const [message] = spy.mock.calls[0];
    expect(String(message)).toContain('PawGuard');
    expect(String(message)).toContain('Built by Mykola Panko');
    expect(String(message)).toContain('https://www.linkedin.com/in/mykola-panko-27116797/');
  });

  it('keeps author metadata in index.html & package.json and keeps map view free of overlays', () => {
    const html = readFileSync(resolve(__dirname, '../../index.html'), 'utf8');
    expect(html).toContain('<meta name="author" content="Mykola Panko" />');

    const pkg = JSON.parse(readFileSync(resolve(__dirname, '../../package.json'), 'utf8')) as {
      author?: string;
    };
    expect(pkg.author).toBe('Mykola Panko');

    const mapSrc = readFileSync(resolve(__dirname, '../components/RescueMapView.tsx'), 'utf8');
    expect(mapSrc).not.toContain('AuthorFooter');
  });
});
