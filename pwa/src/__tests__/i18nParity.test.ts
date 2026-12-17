import fs from 'node:fs';
import path from 'node:path';
import { describe, expect, it } from 'vitest';
import { EN_STRINGS, UK_STRINGS } from '../i18n/strings';

const REQUIRED_V1_KEYS = [
  'filter_all',
  'filter_my_team',
  'search_this_area',
  'map_limit_hint',
  'team_none',
  'team_only_toggle',
  'team_only_hint_off',
  'team_only_hint_on',
  'team_only_confirm_public',
  'private_badge_label',
  'private_badge_tooltip',
  'private_share_toast',
  'private_access_denied',
  'card_not_found',
  'card_load_offline',
  'card_archived_banner',
  'claim_team_btn',
  'claim_team_tooltip',
  'release_team_action',
  'mark_duplicate_action',
  'mark_duplicate_confirm',
  'undo_action',
  'my_team_empty',
  'admin_teams_helper',
  'admin_team_deactivate_action',
  'admin_team_reactivate_action',
  'admin_team_inactive_badge',
  'admin_teams_limit_warning',
  'admin_archived_filter',
  'admin_restore_action'
] as const;

function parseAndroidStringsXml(filePath: string): Map<string, string> {
  const xml = fs.readFileSync(filePath, 'utf8');
  const map = new Map<string, string>();
  const regex = /<string\s+name="([^"]+)">([\s\S]*?)<\/string>/g;
  let match: RegExpExecArray | null;
  while ((match = regex.exec(xml)) !== null) {
    map.set(match[1], match[2].trim());
  }
  return map;
}

describe('i18n UK/EN parity (Web PWA + Android strings.xml)', () => {
  it('has identical keys and non-empty values between EN_STRINGS and UK_STRINGS in Web PWA', () => {
    const enKeys = Object.keys(EN_STRINGS).sort();
    const ukKeys = Object.keys(UK_STRINGS).sort();
    expect(ukKeys).toEqual(enKeys);

    for (const key of enKeys) {
      const enVal = (EN_STRINGS as unknown as Record<string, unknown>)[key];
      const ukVal = (UK_STRINGS as unknown as Record<string, unknown>)[key];
      if (typeof enVal === 'string') {
        expect(enVal.trim().length, `EN_STRINGS.${key} must not be empty`).toBeGreaterThan(0);
        expect(typeof ukVal, `UK_STRINGS.${key} must be a string`).toBe('string');
        expect((ukVal as string).trim().length, `UK_STRINGS.${key} must not be empty`).toBeGreaterThan(0);
      } else if (enVal && typeof enVal === 'object') {
        expect(Object.keys(ukVal as Record<string, unknown>).sort()).toEqual(
          Object.keys(enVal as Record<string, unknown>).sort()
        );
      }
    }

    for (const requiredKey of REQUIRED_V1_KEYS) {
      expect(EN_STRINGS[requiredKey].trim().length).toBeGreaterThan(0);
      expect(UK_STRINGS[requiredKey].trim().length).toBeGreaterThan(0);
    }
  });

  it('has identical keys and non-empty values between Android values/strings.xml and values-uk/strings.xml', () => {
    const repoRoot = path.resolve(__dirname, '..', '..', '..');
    const enXmlPath = path.join(repoRoot, 'app', 'src', 'main', 'res', 'values', 'strings.xml');
    const ukXmlPath = path.join(repoRoot, 'app', 'src', 'main', 'res', 'values-uk', 'strings.xml');

    const enMap = parseAndroidStringsXml(enXmlPath);
    const ukMap = parseAndroidStringsXml(ukXmlPath);

    expect(Array.from(ukMap.keys()).sort()).toEqual(Array.from(enMap.keys()).sort());

    for (const [key, val] of enMap.entries()) {
      expect(val.length, `values/strings.xml "${key}" must not be empty`).toBeGreaterThan(0);
      expect((ukMap.get(key) ?? '').length, `values-uk/strings.xml "${key}" must not be empty`).toBeGreaterThan(0);
    }

    for (const requiredKey of REQUIRED_V1_KEYS) {
      expect(enMap.has(requiredKey), `values/strings.xml missing "${requiredKey}"`).toBe(true);
      expect(ukMap.has(requiredKey), `values-uk/strings.xml missing "${requiredKey}"`).toBe(true);
    }
  });
});
