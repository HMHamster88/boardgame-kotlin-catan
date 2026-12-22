import type { Object3D } from 'three';
import { GLTFLoader } from 'three/addons/loaders/GLTFLoader.js';
import graphicsModelUrl from '../assets/graphics.glb?url';
import { CatanHarbourType, CatanTerrainHexType } from '../domain';

export type HexModelKey = 'forest' | 'mountain' | 'clay' | 'pasture' | 'fields' | 'desert';

export interface HexModelTemplates {
    forest?: Object3D
    mountain?: Object3D
    clay?: Object3D
    pasture?: Object3D
    fields?: Object3D
    desert?: Object3D
    harborBase?: Object3D
    harborAddons?: Partial<Record<CatanHarbourType, Object3D>>
    settlement?: Object3D
    city?: Object3D
    road?: Object3D
}

/**
 * Terrain types replaced by the shared Blender model from src/assets/graphics.glb.
 * Other terrain types keep using the built-in procedural terrain for now.
 */
export const TERRAIN_MODEL_KEYS: Partial<Record<CatanTerrainHexType, HexModelKey>> = {
    [CatanTerrainHexType.FOREST]: 'forest',
    [CatanTerrainHexType.MOUNTAINS]: 'mountain',
    [CatanTerrainHexType.HILLS]: 'clay',
    [CatanTerrainHexType.PASTURE]: 'pasture',
    [CatanTerrainHexType.FIELDS]: 'fields',
    [CatanTerrainHexType.DESERT]: 'desert'
};

const HEX_MODEL_ROOTS: Record<HexModelKey, string> = {
    forest: 'ForestHex_Root',
    mountain: 'MountainHex_Root',
    clay: 'ClayHex_Root',
    pasture: 'PastureHex_Root',
    fields: 'FieldsHex_Root',
    desert: 'DesertHex_Root'
};

const HARBOR_BASE_ROOT = 'HarborBase_Root';

const HARBOR_ADDON_ROOTS: Record<CatanHarbourType, string> = {
    [CatanHarbourType.CLAY]: 'HarborAddon_Clay_Root',
    [CatanHarbourType.ORE]: 'HarborAddon_Ore_Root',
    [CatanHarbourType.GRAIN]: 'HarborAddon_Grain_Root',
    [CatanHarbourType.WOOL]: 'HarborAddon_Wool_Root',
    [CatanHarbourType.WOOD]: 'HarborAddon_Wood_Root',
    [CatanHarbourType.THREE_TO_ONE]: 'HarborAddon_Three_Root'
};

const PROP_MODEL_ROOTS = {
    settlement: 'Settlement_Root',
    city: 'City_Root',
    road: 'Road_Root'
} as const;

let templatesPromise: Promise<HexModelTemplates> | null = null;

/**
 * Loads graphics.glb once and returns the root objects of the enabled hex, harbor, building and road models.
 * A failed load resolves to an empty map so the procedural terrain, harbors, buildings and roads stay usable.
 */
export function loadHexModelTemplates(): Promise<HexModelTemplates> {
    if (!templatesPromise) {
        templatesPromise = new GLTFLoader()
            .loadAsync(graphicsModelUrl)
            .then(gltf => {
                const templates: HexModelTemplates = {};
                for (const key of Object.keys(HEX_MODEL_ROOTS) as HexModelKey[]) {
                    const rootName = HEX_MODEL_ROOTS[key];
                    const root = gltf.scene.getObjectByName(rootName);
                    if (root) {
                        templates[key] = root;
                    } else {
                        console.warn(`Catan 3D: model root "${rootName}" was not found in graphics.glb.`);
                    }
                }

                const harborBase = gltf.scene.getObjectByName(HARBOR_BASE_ROOT);
                if (harborBase) {
                    templates.harborBase = harborBase;
                } else {
                    console.warn(`Catan 3D: model root "${HARBOR_BASE_ROOT}" was not found in graphics.glb.`);
                }

                const harborAddons: Partial<Record<CatanHarbourType, Object3D>> = {};
                for (const type of Object.keys(HARBOR_ADDON_ROOTS) as CatanHarbourType[]) {
                    const rootName = HARBOR_ADDON_ROOTS[type];
                    const root = gltf.scene.getObjectByName(rootName);
                    if (root) {
                        harborAddons[type] = root;
                    } else {
                        console.warn(`Catan 3D: harbor addon root "${rootName}" was not found in graphics.glb.`);
                    }
                }
                templates.harborAddons = harborAddons;

                for (const key of Object.keys(PROP_MODEL_ROOTS) as (keyof typeof PROP_MODEL_ROOTS)[]) {
                    const rootName = PROP_MODEL_ROOTS[key];
                    const root = gltf.scene.getObjectByName(rootName);
                    if (root) {
                        templates[key] = root;
                    } else {
                        console.warn(`Catan 3D: model root "${rootName}" was not found in graphics.glb.`);
                    }
                }
                return templates;
            })
            .catch(error => {
                console.warn('Catan 3D: failed to load graphics.glb, keeping procedural terrain, harbors, buildings and roads.', error);
                return {};
            });
    }
    return templatesPromise;
}
