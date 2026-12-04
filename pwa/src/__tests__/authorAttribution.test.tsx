import { afterEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { AboutAppCard, AboutAppModal } from '../components/AboutAppModal';
import { AuthorFooter } from '../components/AuthorFooter';
import { EN_STRINGS, UK_STRINGS } from '../i18n/strings';
import {
  APP_VERSION,
  logAuthorSignature,
  resetAuthorSignatureForTest
} from '../utils/authorSignature';

const LINKEDIN_URL = 'https://www.linkedin.com/in/mykola-panko-27116797/';

describe('AuthorFooter, About PawGuard section/modal, and creator attribution safeguards', () => {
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
    expect(link).toHaveAttribute('href', LINKEDIN_URL);
    expect(link).toHaveAttribute('target', '_blank');
    expect(link).toHaveAttribute('rel', 'noopener noreferrer');
  });

  it('falls back to plain text span when profileUrl is empty', () => {
    render(<AuthorFooter profileUrl="" />);
    expect(screen.getByTestId('author_footer')).toHaveTextContent('Микола Панько');
    expect(screen.queryByTestId('author_footer_link')).not.toBeInTheDocument();
  });

  it('renders AboutAppCard with description, shared version, and Mykola Panko LinkedIn link', () => {
    render(<AboutAppCard strings={EN_STRINGS} />);
    const card = screen.getByTestId('about_app_section');
    expect(card).toHaveTextContent(EN_STRINGS.aboutAppTitle);
    expect(card).toHaveTextContent(EN_STRINGS.aboutAppDescription);
    expect(card).toHaveTextContent('Mykola Panko');
    expect(screen.getByTestId('about_app_version')).toHaveTextContent(`v${APP_VERSION}`);

    const link = screen.getByTestId('about_app_linkedin_link');
    expect(link).toHaveAttribute('href', LINKEDIN_URL);
    expect(link).toHaveAttribute('target', '_blank');
    expect(link).toHaveAttribute('rel', 'noopener noreferrer');
  });

  it('opens and closes AboutAppModal via close button and Escape key with Ukrainian localization', () => {
    const onClose = vi.fn();
    const { rerender } = render(
      <AboutAppModal open={false} onClose={onClose} strings={UK_STRINGS} />
    );
    expect(screen.queryByTestId('about_app_modal')).not.toBeInTheDocument();

    rerender(<AboutAppModal open={true} onClose={onClose} strings={UK_STRINGS} />);
    const modal = screen.getByTestId('about_app_modal');
    expect(modal).toBeInTheDocument();
    expect(modal).toHaveTextContent(UK_STRINGS.aboutAppTitle);
    expect(modal).toHaveTextContent(UK_STRINGS.aboutAppDescription);
    expect(modal).toHaveTextContent('Микола Панько');
    expect(screen.getByTestId('about_modal_version')).toHaveTextContent(`v${APP_VERSION}`);

    const link = screen.getByTestId('about_modal_linkedin_link');
    expect(link).toHaveAttribute('href', LINKEDIN_URL);
    expect(link).toHaveAttribute('target', '_blank');
    expect(link).toHaveAttribute('rel', 'noopener noreferrer');

    fireEvent.keyDown(window, { key: 'Escape' });
    expect(onClose).toHaveBeenCalledTimes(1);

    fireEvent.click(screen.getByTestId('about_modal_close_button'));
    expect(onClose).toHaveBeenCalledTimes(2);
  });

  it('logs styled console signature exactly once per session without spamming', () => {
    const spy = vi.spyOn(console, 'log').mockImplementation(() => {});

    logAuthorSignature();
    logAuthorSignature();

    expect(spy).toHaveBeenCalledTimes(1);
    const [message] = spy.mock.calls[0];
    expect(String(message)).toContain('PawGuard');
    expect(String(message)).toContain('Built by Mykola Panko');
    expect(String(message)).toContain(LINKEDIN_URL);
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
    expect(mapSrc).not.toContain('AboutAppCard');
  });
});
