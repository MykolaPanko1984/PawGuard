import { expect, Locator, Page } from '@playwright/test';
import { BasePage } from './BasePage';

export class AuthPage extends BasePage {
  readonly root: Locator;
  readonly googleSignInButton: Locator;
  readonly languageEnButton: Locator;
  readonly languageUkButton: Locator;
  readonly emailAuthForm: Locator;
  readonly signInTab: Locator;
  readonly signUpTab: Locator;
  readonly nameInput: Locator;
  readonly emailInput: Locator;
  readonly passwordInput: Locator;
  readonly confirmPasswordInput: Locator;
  readonly forgotPasswordButton: Locator;
  readonly emailSubmitButton: Locator;
  readonly resetNotice: Locator;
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
    this.emailAuthForm = this.byTestId('email_auth_form');
    this.signInTab = this.byTestId('auth_tab_sign_in');
    this.signUpTab = this.byTestId('auth_tab_sign_up');
    this.nameInput = this.byTestId('auth_name_input');
    this.emailInput = this.byTestId('auth_email_input');
    this.passwordInput = this.byTestId('auth_password_input');
    this.confirmPasswordInput = this.byTestId('auth_confirm_password_input');
    this.forgotPasswordButton = this.byTestId('auth_forgot_password_button');
    this.emailSubmitButton = this.byTestId('auth_email_submit_button');
    this.resetNotice = this.byTestId('auth_reset_notice');
    this.emulatorEmailInput = this.byTestId('emulator_login_email_input');
    this.emulatorPasswordInput = this.byTestId('emulator_login_password_input');
    this.emulatorSubmitButton = this.byTestId('emulator_login_submit_button');
    this.errorBanner = this.byTestId('auth_error_banner');
  }

  async expectVisible(): Promise<void> {
    await expect(this.root).toBeVisible({ timeout: 20_000 });
    await expect(this.googleSignInButton).toBeVisible();
  }

  async selectEnglish(): Promise<void> {
    await this.languageEnButton.click();
  }

  async signInWithEmail(email: string, password: string): Promise<void> {
    await this.expectVisible();
    await this.signInTab.click();
    await this.emailInput.fill(email);
    await this.passwordInput.fill(password);
    await this.emailSubmitButton.click();
  }

  async signUpWithEmail(
    fullName: string,
    email: string,
    password: string,
    confirmPassword: string = password
  ): Promise<void> {
    await this.expectVisible();
    await this.signUpTab.click();
    await expect(this.nameInput).toBeVisible();
    await this.nameInput.fill(fullName);
    await this.emailInput.fill(email);
    await this.passwordInput.fill(password);
    await this.confirmPasswordInput.fill(confirmPassword);
    await this.emailSubmitButton.click();
  }

  async signInWithEmulator(email: string, password: string): Promise<void> {
    await this.expectVisible();
    await expect(this.emulatorEmailInput).toBeVisible();
    await this.emulatorEmailInput.fill(email);
    await this.emulatorPasswordInput.fill(password);
    await this.emulatorSubmitButton.click();
  }
}
