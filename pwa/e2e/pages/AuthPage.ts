import { expect, Locator, Page } from '@playwright/test';
import { BasePage } from './BasePage';

export class AuthPage extends BasePage {
  readonly root: Locator;
  readonly googleSignInButton: Locator;
  readonly languageEnButton: Locator;
  readonly languageUkButton: Locator;
  readonly emulatorEmailInput: Locator;
  readonly emulatorPasswordInput: Locator;
  readonly emulatorSubmitButton: Locator;
  readonly errorBanner: Locator;

  constructor(page: Page) {
    super(page);
    this.root = this.byTestId('auth_screen');
    this.googleSignInButton = this.byTestId('google_sign_in_button');
    this.languageEnButton = this.byTestId('auth_language_en_button');
    this.languageUkButton = this.byTestId('auth_language_uk_button');
    this.emulatorEmailInput = this.byTestId('emulator_login_email_input');
    this.emulatorPasswordInput = this.byTestId('emulator_login_password_input');
    this.emulatorSubmitButton = this.byTestId('emulator_login_submit_button');
    this.errorBanner = this.byTestId('auth_error_banner');
  }

  async expectVisible(): Promise<void> {
    await expect(this.root).toBeVisible();
    await expect(this.googleSignInButton).toBeVisible();
  }

  async selectEnglish(): Promise<void> {
    await this.languageEnButton.click();
  }

  async signInWithEmulator(email: string, password: string): Promise<void> {
    await this.expectVisible();
    await expect(this.emulatorEmailInput).toBeVisible();
    await this.emulatorEmailInput.fill(email);
    await this.emulatorPasswordInput.fill(password);
    await this.emulatorSubmitButton.click();
  }
}
