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

describe('Map pin clustering & concentric-ring spiderfy layout', () => {
  it('fans out all 20 pets across 10+6+4 co-located spots into 20 distinct non-overlapping pins when zoomed in', () => {
    const animals: AnimalRecord[] = [
      // 10 pets at the exact same location (area 1)
      ...Array.from({ length: 10 }, (_, i) => makeAnimal(`area1_${i}`, 48.9052, 24.7165)),
      // 6 pets at the exact same location (area 2)
      ...Array.from({ length: 6 }, (_, i) => makeAnimal(`area2_${i}`, 48.9009, 24.7508)),
      // 4 pets at the exact same location (area 3)
      ...Array.from({ length: 4 }, (_, i) => makeAnimal(`area3_${i}`, 48.8780, 24.7780))
    ];

    // Zoomed out (zoom 12): 3 clusters totaling 20 pets (10, 6, 4)
    const clusters = clusterAnimalsByZoom(animals, 12);
    expect(clusters.map((c) => c.animals.length).sort((a, b) => b - a)).toEqual([10, 6, 4]);

    // Zoomed in (zoom 16): all 20 pets get unique, non-overlapping screen coordinates
    const placements = spreadOverlappingPins(animals, 16);
    expect(placements).toHaveLength(20);
    expect(placements.every((p) => p.isSpread)).toBe(true);

    // Verify group sizes match 10, 6, and 4
    const groupSizesByArea = [
      placements.find((p) => p.animal.id === 'area1_0')?.groupAnimals.length,
      placements.find((p) => p.animal.id === 'area2_0')?.groupAnimals.length,
      placements.find((p) => p.animal.id === 'area3_0')?.groupAnimals.length
    ];
    expect(groupSizesByArea).toEqual([10, 6, 4]);

    // Verify no two pins in the entire 20-pet map collide in pixel space at zoom 16
    const points = placements.map((p) => ({
      id: p.animal.id,
      ...latLngToWorldPx(p.displayLat, p.displayLng, 16)
    }));
    for (let i = 0; i < points.length; i++) {
      for (let j = i + 1; j < points.length; j++) {
        const distPx = Math.hypot(points[i].x - points[j].x, points[i].y - points[j].y);
        expect(distPx).toBeGreaterThanOrEqual(36);
      }
    }
  });

  it('keeps isolated pins at their exact GPS coordinates and separates pairs cleanly', () => {
    const solo = makeAnimal('solo', 48.9200, 24.7100);
    const pairA = makeAnimal('pair_a', 48.9009, 24.7508);
    const pairB = makeAnimal('pair_b', 48.9009, 24.7508);

    const placements = spreadOverlappingPins([solo, pairA, pairB], 16);
    const soloPlacement = placements.find((p) => p.animal.id === 'solo')!;
    expect(soloPlacement.isSpread).toBe(false);
    expect(soloPlacement.displayLat).toBeCloseTo(solo.latitude, 6);
    expect(soloPlacement.displayLng).toBeCloseTo(solo.longitude, 6);
    expect(soloPlacement.groupAnimals).toHaveLength(1);

    const pA = placements.find((p) => p.animal.id === 'pair_a')!;
    const pB = placements.find((p) => p.animal.id === 'pair_b')!;
    expect(pA.isSpread).toBe(true);
    expect(pB.isSpread).toBe(true);
    expect(pA.groupAnimals.map((a) => a.id)).toEqual(['pair_a', 'pair_b']);

    const pxA = latLngToWorldPx(pA.displayLat, pA.displayLng, 16);
    const pxB = latLngToWorldPx(pB.displayLat, pB.displayLng, 16);
    expect(Math.hypot(pxA.x - pxB.x, pxA.y - pxB.y)).toBeGreaterThanOrEqual(48);
  });
});
