import { Page } from '@playwright/test';
import { AdminPage } from './AdminPage';
import { AuthPage } from './AuthPage';
import { BlockedPage } from './BlockedPage';
import { DashboardPage } from './DashboardPage';
import { PetDetailPage } from './PetDetailPage';
import { PetEditorPage } from './PetEditorPage';
import { ProfilePage } from './ProfilePage';

export class PageManager {
  private _auth?: AuthPage;
  private _dashboard?: DashboardPage;
  private _petEditor?: PetEditorPage;
  private _petDetail?: PetDetailPage;
  private _profile?: ProfilePage;
  private _admin?: AdminPage;
  private _blocked?: BlockedPage;

  constructor(private readonly page: Page) {}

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

  get admin(): AdminPage {
    return (this._admin ??= new AdminPage(this.page));
  }

  get blocked(): BlockedPage {
    return (this._blocked ??= new BlockedPage(this.page));
  }
}
