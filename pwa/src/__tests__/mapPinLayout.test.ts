import { describe, expect, it } from 'vitest';
import { AnimalRecord } from '../types/models';
import {
  clusterAnimalsByZoom,
  latLngToWorldPx,
  spreadOverlappingPins
} from '../utils/mapPinLayout';

function makeAnimal(id: string, lat: number, lng: number, name = id): AnimalRecord {
  return {
    id,
    registryScope: 'public_rescue',
    name,
    species: 'DOG',
    status: 'ON_STREET',
    shelterName: '',
    adopterName: '',
    adopterPhone: '',
    adopterAddress: '',
    fosterName: '',
    fosterPhone: '',
    fosterAddress: '',
    age: '2y',
    sex: 'MALE',
    sterilizationStatus: 'not_sterilized',
    tagNumber: '',
    tags: [],
    healthNotes: '',
    vaccinations: [],
    urgentAdoption: false,
    urgentReason: '',
    latitude: lat,
    longitude: lng,
    locationLabel: 'Ivano-Frankivsk',
    medicalCardName: null,
    medicalCardMimeType: null,
    medicalCardSummary: null,
    coverPhotoBase64: null,
    photoCount: 0,
    videoCount: 0,
    videoLink: null,
    createdByUid: 'u1',
    createdByName: 'Volunteer',
    createdByEmail: 'v@example.com',
    createdByApprovedUser: true,
    updatedByUid: 'u1',
    updatedByName: 'Volunteer',
    createdAt: null,
    updatedAt: null,
    updateHistory: []
  };
}

describe('Map pin clustering & Google Maps-style partial-overlap layout', () => {
  it('separates all 20 pets across 10+6+4 dense spots with tight partial overlap right near their true coordinates', () => {
    const animals: AnimalRecord[] = [
      // 10 pets in area 1 (mix of exact same & slightly different nearby coordinates)
      ...Array.from({ length: 10 }, (_, i) =>
        makeAnimal(`area1_${i}`, 48.9052 + (i % 3) * 0.00002, 24.7165 + Math.floor(i / 3) * 0.00002)
      ),
      // 6 pets in area 2
      ...Array.from({ length: 6 }, (_, i) =>
        makeAnimal(`area2_${i}`, 48.9009 + (i % 2) * 0.00001, 24.7508)
      ),
      // 4 pets in area 3
      ...Array.from({ length: 4 }, (_, i) => makeAnimal(`area3_${i}`, 48.878, 24.778))
    ];

    // Zoomed out (zoom 12): 3 clusters totaling 20 pets (10, 6, 4)
    const clusters = clusterAnimalsByZoom(animals, 12);
    expect(clusters.map((c) => c.animals.length).sort((a, b) => b - a)).toEqual([10, 6, 4]);

    // Zoomed in (zoom 16): all 20 pets get unique, clickable partial-overlap coordinates
    const placements = spreadOverlappingPins(animals, 16);
    expect(placements).toHaveLength(20);

    // First anchor pin of each dense spot stays unmoved on its exact real coordinate
    expect(placements.some((p) => p.animal.id.startsWith('area3_') && !p.isSpread)).toBe(true);

    // Every pair across all 20 pets is at least ~21.5px apart (crisp partial overlap, all clickable)
    const points = placements.map((p) => ({
      id: p.animal.id,
      orig: latLngToWorldPx(p.anchorLat, p.anchorLng, 16),
      disp: latLngToWorldPx(p.displayLat, p.displayLng, 16)
    }));
    for (let i = 0; i < points.length; i++) {
      // Stays tightly anchored near the real location (no wide 100px+ spider-web displacement)
      const drift = Math.hypot(
        points[i].disp.x - points[i].orig.x,
        points[i].disp.y - points[i].orig.y
      );
      expect(drift).toBeLessThan(70);

      for (let j = i + 1; j < points.length; j++) {
        const distPx = Math.hypot(
          points[i].disp.x - points[j].disp.x,
          points[i].disp.y - points[j].disp.y
        );
        expect(distPx).toBeGreaterThanOrEqual(21.5);
      }
    }
  });

  it('keeps nearby pins with different coordinates (>22px apart) untouched at their exact GPS locations', () => {
    // Two pins ~27px apart at zoom 16 (visually partially overlapping on 36px circles, like Google Maps)
    const pinA = makeAnimal('near_a', 48.9009, 24.7508);
    const pinB = makeAnimal('near_b', 48.9009, 24.75138);

    const pxA = latLngToWorldPx(pinA.latitude, pinA.longitude, 16);
    const pxB = latLngToWorldPx(pinB.latitude, pinB.longitude, 16);
    const rawDist = Math.hypot(pxA.x - pxB.x, pxA.y - pxB.y);
    expect(rawDist).toBeGreaterThan(22);
    expect(rawDist).toBeLessThan(36);

    const placements = spreadOverlappingPins([pinA, pinB], 16);
    const placedA = placements.find((p) => p.animal.id === 'near_a')!;
    const placedB = placements.find((p) => p.animal.id === 'near_b')!;

    // Neither pin should be displaced because they already have natural partial overlap
    expect(placedA.isSpread).toBe(false);
    expect(placedB.isSpread).toBe(false);
    expect(placedA.displayLat).toBeCloseTo(pinA.latitude, 6);
    expect(placedA.displayLng).toBeCloseTo(pinA.longitude, 6);
    expect(placedB.displayLat).toBeCloseTo(pinB.latitude, 6);
    expect(placedB.displayLng).toBeCloseTo(pinB.longitude, 6);
  });
});
