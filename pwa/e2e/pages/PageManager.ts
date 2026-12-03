import { Page } from '@playwright/test';
import { AuthPage } from './AuthPage';
import { DashboardPage } from './DashboardPage';
import { PetDetailPage } from './PetDetailPage';
import { PetEditorPage } from './PetEditorPage';
import { ProfilePage } from './ProfilePage';

/**
 * Central Page Object Model registry injected via base.fixture.ts.
 */
export class PageManager {
  private _auth?: AuthPage;
  private _dashboard?: DashboardPage;
  private _petEditor?: PetEditorPage;
  private _petDetail?: PetDetailPage;
  private _profile?: ProfilePage;

  constructor(public readonly page: Page) {}

  get auth(): AuthPage {
    return (this._auth ??= new AuthPage(this.page));
  }

  get dashboard(): DashboardPage {
    return (this._dashboard ??= new DashboardPage(this.page));
  }

  get petEditor(): PetEditorPage {
    return (this._petEditor ??= new PetEditorPage(this.page));
  }

  get petDetail(): PetDetailPage {
    return (this._petDetail ??= new PetDetailPage(this.page));
  }

  get profile(): ProfilePage {
    return (this._profile ??= new ProfilePage(this.page));
  }
}
