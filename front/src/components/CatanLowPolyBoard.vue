<template>
    <div ref="hostRef" class="catan-3d-host"></div>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch, type PropType } from 'vue';
import * as THREE from 'three';
import { OrbitControls } from 'three/addons/controls/OrbitControls.js';
import { loadHexModelTemplates, TERRAIN_MODEL_KEYS, type HexModelTemplates } from './catanHexModels';
import {
    distinct,
    getEdgeVerticesPositions,
    getHexEdgesPositions,
    getHexVerticesPositions,
    pointyHexToPixel,
    type Player,
    type Vector2D,
    type Vector2DLike
} from 'boardgame-web-common';
import {
    CatanHarbourType,
    CatanIntersectionObjectType,
    CatanTerrainHexType,
    type CatanField,
    type CatanRoad,
    type CatanTerrainHex
} from '../domain';

type Rng = () => number;

interface TerrainStyle {
    top: string
}

const HEX_RADIUS = 0.975;
const HEX_HEIGHT = 0.38;
const TOKEN_RADIUS = 0.34;
const WATER_LEVEL = -0.23;
const OCEAN_HEX_RADIUS = 0.85;
const OCEAN_RADIUS = 38;
const OCEAN_WAVE_AMPLITUDE = 0.115;
const OCEAN_HORIZON_COLOR = '#4aa8d8';
const WATER_PALETTE = ['#1e8ec7', '#279bd3', '#31a8dc', '#3db4e3', '#4ec1eb', '#68cff2'];
const HARBOR_COAST_OFFSET = 0.52;
// Sandy coast profile: a dry shelf under coastal roads/buildings, then a slope dipping below the waves.
const COAST_PROFILE = [
    { offset: -0.012, y: -0.001, color: '#d9c795' },
    { offset: 0.28, y: -0.010, color: '#d9c795' },
    { offset: 0.38, y: -0.075, color: '#d3bb89' },
    { offset: 0.48, y: -0.185, color: '#c5ad7f' },
    { offset: 0.56, y: -0.300, color: '#a89573' },
    { offset: 0.68, y: -0.440, color: '#8c7e66' }
];
const TAP_MOVE_TOLERANCE = 6;
const PAN_LIMIT_FACTOR = 0.58;
// Two adjacent hexes with a small margin: max zoom should leave roughly two tiles on screen.
const TWO_HEX_MIN_ZOOM_WIDTH = Math.sqrt(3) * 2 * 1.10;
const TWO_HEX_MIN_ZOOM_HEIGHT = 2 * 1.12;

const TERRAIN_STYLES: Record<CatanTerrainHexType, TerrainStyle> = {
    [CatanTerrainHexType.FOREST]: { top: '#4d8a5d' },
    [CatanTerrainHexType.PASTURE]: { top: '#8fbe64' },
    [CatanTerrainHexType.FIELDS]: { top: '#ddb655' },
    [CatanTerrainHexType.HILLS]: { top: '#c4704e' },
    [CatanTerrainHexType.MOUNTAINS]: { top: '#8d989f' },
    [CatanTerrainHexType.DESERT]: { top: '#d9c795' }
};

const HARBOUR_COLORS: Record<CatanHarbourType, string> = {
    [CatanHarbourType.THREE_TO_ONE]: '#3ea5dc',
    [CatanHarbourType.CLAY]: '#c96442',
    [CatanHarbourType.ORE]: '#7f8a91',
    [CatanHarbourType.GRAIN]: '#dfb64f',
    [CatanHarbourType.WOOL]: '#ffffff',
    [CatanHarbourType.WOOD]: '#a37245'
};

const props = defineProps({
    field: {
        type: Object as PropType<CatanField>,
        required: true
    },
    players: {
        type: Array as PropType<Player[]>,
        default: () => []
    },
    longestRoad: {
        type: Array as PropType<CatanRoad[]>,
        default: () => []
    },
    allDiceValue: {
        type: Number,
        default: 0
    },
    highlightVertices: {
        type: Function as PropType<(position: Vector2DLike) => boolean>,
        required: false
    },
    highlightEdges: {
        type: Function as PropType<(position: Vector2DLike) => boolean>,
        required: false
    },
    interactive: {
        type: Boolean,
        default: true
    }
});

const emit = defineEmits<{
    (e: 'hexClick', hex: CatanTerrainHex): void
    (e: 'roadOverlayClick', position: Vector2D): void
    (e: 'intersectionOverlayClick', position: Vector2D): void
    (e: 'unavailable'): void
}>();

const hostRef = ref<HTMLDivElement | null>(null);

let renderer: THREE.WebGLRenderer | null = null;
let scene: THREE.Scene | null = null;
let camera: THREE.PerspectiveCamera | null = null;
let controls: OrbitControls | null = null;
let staticGroup: THREE.Group | null = null;
let dynamicGroup: THREE.Group | null = null;
let sunLight: THREE.DirectionalLight | null = null;
let raycaster: THREE.Raycaster | null = null;
let resizeObserver: ResizeObserver | null = null;
let hexPickMeshes: THREE.Mesh[] = [];
let edgePickMeshes: THREE.Mesh[] = [];
let vertexPickMeshes: THREE.Mesh[] = [];
let mounted = false;
let cameraInitialized = false;
let centerX = 0;
let centerZ = 0;
let boardRadius = 5;
let textureAnisotropy = 1;
let hexModelTemplates: HexModelTemplates = {};
let pointerDown: { x: number; y: number; pointerId: number } | null = null;
let renderRequestId: number | null = null;
const activePointers = new Set<number>();
const twoFingerTouches = new Map<number, { x: number; y: number }>();
let twoFingerAngle: number | null = null;
let twoFingerDistance: number | null = null;
let twoFingerMidX: number | null = null;
let twoFingerMidY: number | null = null;

const numberTextures = new Map<number, THREE.CanvasTexture>();
const harborTextures = new Map<CatanHarbourType, THREE.CanvasTexture>();

const BUILDING_WALL_MATERIAL = 'FH_Player_Wall';
const BUILDING_ROOF_MATERIAL = 'FH_Player_Roof';
const ROAD_MAIN_MATERIAL = 'FH_Road_Player_Main';
const ROAD_LIGHT_MATERIAL = 'FH_Road_Player_Light';
const ROAD_DARK_MATERIAL = 'FH_Road_Player_Dark';
const ROAD_CURB_MATERIAL = 'FH_Road_Curb';

interface PlayerTint {
    wall: THREE.MeshStandardMaterial
    roof: THREE.MeshStandardMaterial
    roadMain: THREE.MeshStandardMaterial
    roadLight: THREE.MeshStandardMaterial
    roadDark: THREE.MeshStandardMaterial
    roadMainGlow: THREE.MeshStandardMaterial
    roadLightGlow: THREE.MeshStandardMaterial
    roadDarkGlow: THREE.MeshStandardMaterial
}

const playerTints = new Map<string, PlayerTint>();

const longestRoadGoldMaterial = new THREE.MeshStandardMaterial({
    color: '#ffcf3f',
    flatShading: true,
    roughness: 0.32,
    metalness: 0.18,
    emissive: new THREE.Color('#ff9d1a'),
    emissiveIntensity: 0.68
});

const fieldVertices = computed(() => distinct(
    props.field.hexes.flatMap(hex => getHexVerticesPositions(hex.position)),
    vertex => vertex.toString()
));

const fieldEdges = computed(() => distinct(
    props.field.hexes.flatMap(hex => getHexEdgesPositions(hex.position)),
    edge => edge.toString()
));

const highlightedVertices = computed(() => {
    if (!props.highlightVertices) {
        return [];
    }
    return fieldVertices.value.filter(vertex => props.highlightVertices!(vertex));
});

const highlightedEdges = computed(() => {
    if (!props.highlightEdges) {
        return [];
    }
    return fieldEdges.value.filter(edge => props.highlightEdges!(edge));
});

const terrainSignature = computed(() => {
    const hexes = props.field.hexes
        .map(hex => `${hex.position.x},${hex.position.y},${hex.type},${hex.circularNumber}`)
        .join('|');
    const harbors = props.field.harbours
        .map(harbor => `${harbor.position.x},${harbor.position.y},${harbor.type}`)
        .join('|');
    return `${hexes}#${harbors}`;
});

const dynamicSignature = computed(() => {
    const roads = props.field.roads.map(road => `${road.position.x},${road.position.y},${road.playerId}`).join('|');
    const intersections = props.field.intersections
        .map(intersection => `${intersection.position.x},${intersection.position.y}:${intersection.intersectionObjects
            .map(object => `${object.type}:${object.playerId}`).join(',')}`)
        .join('|');
    const players = props.players.map(player => `${player.userId}:${player.color}`).join('|');
    const longest = props.longestRoad.map(road => `${road.position.x},${road.position.y}`).join('|');
    const vertices = highlightedVertices.value.map(vertex => `${vertex.x},${vertex.y}`).join('|');
    const edges = highlightedEdges.value.map(edge => `${edge.x},${edge.y}`).join('|');
    return [
        roads,
        intersections,
        `${props.field.robberPos.x},${props.field.robberPos.y}`,
        players,
        longest,
        vertices,
        edges,
        props.allDiceValue
    ].join('~');
});

function makeRng(seed: number): Rng {
    let state = seed >>> 0;
    return () => {
        state = (Math.imul(state, 1664525) + 1013904223) >>> 0;
        return state / 4294967296;
    };
}

function hashSeed(x: number, y: number, offset = 0) {
    let hash = Math.imul(x + 31, 374761393) ^ Math.imul(y + 17, 668265263) ^ Math.imul(offset + 7, 2246822519);
    hash = Math.imul(hash ^ (hash >>> 13), 1274126177);
    return (hash ^ (hash >>> 16)) >>> 0;
}

function rawWorld(position: Vector2DLike) {
    const pixel = pointyHexToPixel(position, 10);
    return { x: pixel.x / 60, z: pixel.y / 60 };
}

function worldAt(position: Vector2DLike, y = 0) {
    const raw = rawWorld(position);
    return new THREE.Vector3(raw.x - centerX, y, raw.z - centerZ);
}

function coordinateKey(position: Vector2DLike) {
    return `${position.x},${position.y}`;
}

function computeBoardMetrics() {
    if (props.field.hexes.length === 0) {
        centerX = 0;
        centerZ = 0;
        boardRadius = 5;
        return;
    }
    const centers = props.field.hexes.map(hex => rawWorld(hex.position));
    const minX = Math.min(...centers.map(center => center.x));
    const maxX = Math.max(...centers.map(center => center.x));
    const minZ = Math.min(...centers.map(center => center.z));
    const maxZ = Math.max(...centers.map(center => center.z));
    centerX = (minX + maxX) / 2;
    centerZ = (minZ + maxZ) / 2;
    const farthest = Math.max(...centers.map(center => Math.hypot(center.x - centerX, center.z - centerZ)));
    boardRadius = farthest + 2.05;
}

function standardMaterial(color: THREE.ColorRepresentation, options: THREE.MeshStandardMaterialParameters = {}) {
    return new THREE.MeshStandardMaterial({
        color,
        flatShading: true,
        roughness: 0.92,
        metalness: 0.02,
        ...options
    });
}

function invisiblePickMaterial() {
    return new THREE.MeshBasicMaterial({
        transparent: true,
        opacity: 0,
        depthWrite: false,
        colorWrite: false
    });
}

function addShadowSettings(mesh: THREE.Mesh, cast = true, receive = true) {
    mesh.castShadow = cast;
    mesh.receiveShadow = receive;
    return mesh;
}

function getNumberTexture(value: number) {
    const cached = numberTextures.get(value);
    if (cached) {
        return cached;
    }
    const canvas = document.createElement('canvas');
    canvas.width = 256;
    canvas.height = 256;
    const context = canvas.getContext('2d')!;
    context.clearRect(0, 0, 256, 256);
    const hot = value === 6 || value === 8;
    context.textAlign = 'center';
    context.textBaseline = 'middle';
    context.font = '800 118px "Segoe UI", Arial, sans-serif';
    context.fillStyle = hot ? '#c84838' : '#2d4239';
    context.fillText(String(value), 128, 108);

    const pipCount = value === 2 || value === 12 ? 1
        : value === 3 || value === 11 ? 2
            : value === 4 || value === 10 ? 3
                : value === 5 || value === 9 ? 4 : 5;
    const spacing = 21;
    const startX = 128 - (pipCount - 1) * spacing / 2;
    context.fillStyle = hot ? '#c84838' : '#46584f';
    for (let index = 0; index < pipCount; index++) {
        context.beginPath();
        context.arc(startX + index * spacing, 188, 6.5, 0, Math.PI * 2);
        context.fill();
    }

    const texture = new THREE.CanvasTexture(canvas);
    texture.colorSpace = THREE.SRGBColorSpace;
    texture.anisotropy = textureAnisotropy;
    numberTextures.set(value, texture);
    return texture;
}

function getHarborTexture(type: CatanHarbourType) {
    const cached = harborTextures.get(type);
    if (cached) {
        return cached;
    }
    const canvas = document.createElement('canvas');
    canvas.width = 256;
    canvas.height = 128;
    const context = canvas.getContext('2d')!;
    context.clearRect(0, 0, 256, 128);
    context.beginPath();
    context.roundRect(8, 26, 240, 76, 38);
    context.fillStyle = '#fffdf8';
    context.fill();
    context.lineWidth = 6;
    context.strokeStyle = '#d8cfbc';
    context.stroke();
    context.beginPath();
    context.arc(58, 64, 22, 0, Math.PI * 2);
    context.fillStyle = HARBOUR_COLORS[type];
    context.fill();
    if (type === CatanHarbourType.WOOL) {
        // White wool swatch needs an outline to stay visible on the pale badge.
        context.lineWidth = 7;
        context.strokeStyle = '#8a8275';
        context.stroke();
    }
    context.fillStyle = '#30463d';
    context.font = '800 46px "Segoe UI", Arial, sans-serif';
    context.textAlign = 'center';
    context.textBaseline = 'middle';
    context.fillText(type === CatanHarbourType.THREE_TO_ONE ? '3:1' : '2:1', 163, 66);

    const texture = new THREE.CanvasTexture(canvas);
    texture.colorSpace = THREE.SRGBColorSpace;
    texture.anisotropy = textureAnisotropy;
    harborTextures.set(type, texture);
    return texture;
}

function createHexPrismGeometry(radius: number, height: number) {
    const corners: [number, number][] = [
        [0.8660254, 0.5],
        [0.8660254, -0.5],
        [0, -1],
        [-0.8660254, -0.5],
        [-0.8660254, 0.5],
        [0, 1]
    ].map(([x, z]) => [x * radius, z * radius]);

    const positions: number[] = [];
    for (let index = 0; index < 6; index++) {
        const current = corners[index]!;
        const next = corners[(index + 1) % 6]!;
        positions.push(0, 0, 0, current[0], 0, current[1], next[0], 0, next[1]);
    }
    for (let index = 0; index < 6; index++) {
        const current = corners[index]!;
        const next = corners[(index + 1) % 6]!;
        positions.push(
            current[0], 0, current[1],
            current[0], -height, current[1],
            next[0], -height, next[1],

            current[0], 0, current[1],
            next[0], -height, next[1],
            next[0], 0, next[1]
        );
    }
    const geometry = new THREE.BufferGeometry();
    geometry.setAttribute('position', new THREE.Float32BufferAttribute(positions, 3));
    geometry.computeVertexNormals();
    geometry.addGroup(0, 18, 0);
    geometry.addGroup(18, 36, 1);
    return geometry;
}

function ringSpot(index: number, count: number, rng: Rng) {
    const angle = (index / count) * Math.PI * 2 + (rng() - 0.5) * 0.55;
    const radius = 0.57 + rng() * 0.11;
    return { x: Math.cos(angle) * radius, z: Math.sin(angle) * radius };
}

function treeColor(rng: Rng) {
    const palette = ['#2f6b4a', '#3b7c56', '#286044', '#43875d'];
    return palette[Math.floor(rng() * palette.length)]!;
}

function addForestProps(group: THREE.Group, rng: Rng) {
    for (let index = 0; index < 4; index++) {
        const spot = ringSpot(index, 4, rng);
        const scale = 0.82 + rng() * 0.3;
        const trunk = addShadowSettings(new THREE.Mesh(
            new THREE.CylinderGeometry(0.027, 0.035, 0.12, 5),
            standardMaterial('#6d4b2f')
        ));
        trunk.position.set(spot.x, 0.06, spot.z);
        group.add(trunk);

        const coneHeight = 0.42 * scale;
        const foliage = addShadowSettings(new THREE.Mesh(
            new THREE.ConeGeometry(0.165 * scale, coneHeight, 5),
            standardMaterial(treeColor(rng))
        ));
        foliage.position.set(spot.x, 0.12 + coneHeight / 2, spot.z);
        foliage.rotation.y = rng() * Math.PI;
        group.add(foliage);
    }
}

function addPastureProps(group: THREE.Group, rng: Rng) {
    for (let index = 0; index < 2; index++) {
        const spot = ringSpot(index, 2, rng);
        const bodyColor = index === 1 && rng() > 0.5 ? '#d9d1c2' : '#f5efe0';
        const body = addShadowSettings(new THREE.Mesh(
            new THREE.IcosahedronGeometry(0.105, 0),
            standardMaterial(bodyColor)
        ));
        body.scale.set(1.35, 0.95, 1.05);
        body.position.set(spot.x, 0.115, spot.z);
        body.rotation.y = rng() * Math.PI * 2;
        group.add(body);

        const headAngle = body.rotation.y;
        const head = addShadowSettings(new THREE.Mesh(
            new THREE.IcosahedronGeometry(0.05, 0),
            standardMaterial('#4b4b44')
        ));
        head.position.set(
            spot.x + Math.cos(headAngle) * 0.135,
            0.15,
            spot.z - Math.sin(headAngle) * 0.135
        );
        group.add(head);
    }

    for (let index = 0; index < 3; index++) {
        const angle = index / 3 * Math.PI * 2 + 0.4;
        const radius = 0.58 + rng() * 0.1;
        const tuft = addShadowSettings(new THREE.Mesh(
            new THREE.ConeGeometry(0.055, 0.14, 4),
            standardMaterial('#5e9244')
        ));
        tuft.position.set(Math.cos(angle) * radius, 0.07, Math.sin(angle) * radius);
        group.add(tuft);
    }
}

function addFieldsProps(group: THREE.Group, rng: Rng) {
    for (let index = 0; index < 4; index++) {
        const spot = ringSpot(index, 4, rng);
        const height = 0.3 + rng() * 0.1;
        const color = index % 2 === 0 ? '#d9a63a' : '#c8942e';
        const sheaf = addShadowSettings(new THREE.Mesh(
            new THREE.ConeGeometry(0.095, height, 5),
            standardMaterial(color)
        ));
        sheaf.position.set(spot.x, height / 2 + 0.01, spot.z);
        sheaf.rotation.y = rng() * Math.PI;
        group.add(sheaf);
    }
}

function addHillsProps(group: THREE.Group, rng: Rng) {
    for (let index = 0; index < 2; index++) {
        const spot = ringSpot(index, 2, rng);
        const scale = index === 0 ? 1 : 0.72;
        const mound = addShadowSettings(new THREE.Mesh(
            new THREE.DodecahedronGeometry(0.235 * scale, 0),
            standardMaterial(index === 0 ? '#b35f42' : '#c8704d')
        ));
        mound.scale.set(1, 0.6, 0.92);
        mound.position.set(spot.x, 0.135 * scale, spot.z);
        mound.rotation.y = rng() * Math.PI;
        group.add(mound);
    }
}

function addMountainsProps(group: THREE.Group, rng: Rng) {
    const peaks = [
        { angle: 0.35, radius: 0.58, height: 0.66, baseRadius: 0.23 },
        { angle: 0.35 + Math.PI, radius: 0.59, height: 0.46, baseRadius: 0.17 }
    ];
    peaks.forEach((peak, index) => {
        const angle = peak.angle + (rng() - 0.5) * 0.4;
        const x = Math.cos(angle) * peak.radius;
        const z = Math.sin(angle) * peak.radius;
        const color = index === 0 ? '#7d8992' : '#8d999f';
        const mountain = addShadowSettings(new THREE.Mesh(
            new THREE.ConeGeometry(peak.baseRadius, peak.height, 5),
            standardMaterial(color)
        ));
        mountain.position.set(x, peak.height / 2, z);
        mountain.rotation.y = rng() * Math.PI;
        group.add(mountain);

        const snowHeight = peak.height * 0.4;
        const snow = addShadowSettings(new THREE.Mesh(
            new THREE.ConeGeometry(peak.baseRadius * 0.43, snowHeight, 5),
            standardMaterial('#eef3f5')
        ));
        snow.position.set(x, peak.height - snowHeight / 2 + 0.02, z);
        snow.rotation.y = mountain.rotation.y;
        group.add(snow);
    });
}

function addDesertProps(group: THREE.Group, rng: Rng) {
    for (let index = 0; index < 2; index++) {
        const spot = ringSpot(index, 2, rng);
        const dune = addShadowSettings(new THREE.Mesh(
            new THREE.IcosahedronGeometry(0.21, 0),
            standardMaterial(index === 0 ? '#e4d1a1' : '#d6bf8a')
        ));
        dune.scale.set(1.35, 0.4, 0.95);
        dune.position.set(spot.x, 0.08, spot.z);
        dune.rotation.y = rng() * Math.PI;
        group.add(dune);
    }
    const rockAngle = rng() * Math.PI * 2;
    const rock = addShadowSettings(new THREE.Mesh(
        new THREE.DodecahedronGeometry(0.075, 0),
        standardMaterial('#b8a278')
    ));
    rock.position.set(Math.cos(rockAngle) * 0.6, 0.075, Math.sin(rockAngle) * 0.6);
    group.add(rock);
}

function buildTerrainProps(hex: CatanTerrainHex, group: THREE.Group) {
    const rng = makeRng(hashSeed(hex.position.x, hex.position.y, hex.type.length));
    switch (hex.type) {
        case CatanTerrainHexType.FOREST:
            addForestProps(group, rng);
            break;
        case CatanTerrainHexType.PASTURE:
            addPastureProps(group, rng);
            break;
        case CatanTerrainHexType.FIELDS:
            addFieldsProps(group, rng);
            break;
        case CatanTerrainHexType.HILLS:
            addHillsProps(group, rng);
            break;
        case CatanTerrainHexType.MOUNTAINS:
            addMountainsProps(group, rng);
            break;
        case CatanTerrainHexType.DESERT:
            addDesertProps(group, rng);
            break;
    }
}

function cloneModelWithShadows(template: THREE.Object3D): THREE.Object3D {
    const model = template.clone(true);
    model.traverse(object => {
        if (object instanceof THREE.Mesh) {
            object.castShadow = true;
            object.receiveShadow = true;
            object.userData.externalAsset = true;
        }
    });
    return model;
}

function isMaterialNamed(material: THREE.Material, baseName: string) {
    return material.name === baseName || material.name.startsWith(`${baseName}.`);
}

function getPlayerTint(color: THREE.ColorRepresentation): PlayerTint {
    const baseColor = new THREE.Color(color);
    const key = baseColor.getHexString();
    let tint = playerTints.get(key);
    if (!tint) {
        const roofColor = baseColor.clone().multiplyScalar(0.56);
        const roadLightColor = baseColor.clone().lerp(new THREE.Color(0xffffff), 0.34);
        const roadDarkColor = baseColor.clone().multiplyScalar(0.58);
        const glowMainColor = baseColor.clone().lerp(new THREE.Color(0xffffff), 0.12);
        const glowLightColor = roadLightColor.clone().lerp(new THREE.Color(0xffffff), 0.16);
        const glowDarkColor = roadDarkColor.clone().multiplyScalar(1.15).lerp(new THREE.Color(0xffffff), 0.05);
        tint = {
            wall: new THREE.MeshStandardMaterial({
                color: baseColor,
                flatShading: true,
                roughness: 0.88,
                metalness: 0.0
            }),
            roof: new THREE.MeshStandardMaterial({
                color: roofColor,
                flatShading: true,
                roughness: 0.82,
                metalness: 0.0
            }),
            roadMain: new THREE.MeshStandardMaterial({
                color: baseColor,
                flatShading: true,
                roughness: 0.86,
                metalness: 0.0
            }),
            roadLight: new THREE.MeshStandardMaterial({
                color: roadLightColor,
                flatShading: true,
                roughness: 0.86,
                metalness: 0.0
            }),
            roadDark: new THREE.MeshStandardMaterial({
                color: roadDarkColor,
                flatShading: true,
                roughness: 0.88,
                metalness: 0.0
            }),
            roadMainGlow: new THREE.MeshStandardMaterial({
                color: glowMainColor,
                flatShading: true,
                roughness: 0.72,
                metalness: 0.0,
                emissive: baseColor.clone(),
                emissiveIntensity: 0.62
            }),
            roadLightGlow: new THREE.MeshStandardMaterial({
                color: glowLightColor,
                flatShading: true,
                roughness: 0.72,
                metalness: 0.0,
                emissive: baseColor.clone().lerp(new THREE.Color(0xffffff), 0.18),
                emissiveIntensity: 0.56
            }),
            roadDarkGlow: new THREE.MeshStandardMaterial({
                color: glowDarkColor,
                flatShading: true,
                roughness: 0.76,
                metalness: 0.0,
                emissive: baseColor.clone(),
                emissiveIntensity: 0.58
            })
        };
        playerTints.set(key, tint);
    }
    return tint;
}

function replaceModelMaterials(model: THREE.Object3D, replaceMaterial: (material: THREE.Material) => THREE.Material) {
    model.traverse(object => {
        if (!(object instanceof THREE.Mesh)) {
            return;
        }
        object.material = Array.isArray(object.material)
            ? object.material.map(replaceMaterial)
            : replaceMaterial(object.material);
    });
}

function tintBuildingModel(model: THREE.Object3D, color: THREE.ColorRepresentation) {
    const tint = getPlayerTint(color);
    replaceModelMaterials(model, material => {
        if (isMaterialNamed(material, BUILDING_WALL_MATERIAL)) {
            return tint.wall;
        }
        if (isMaterialNamed(material, BUILDING_ROOF_MATERIAL)) {
            return tint.roof;
        }
        return material;
    });
}

function tintRoadModel(model: THREE.Object3D, color: THREE.ColorRepresentation, highlight: boolean) {
    const tint = getPlayerTint(color);
    replaceModelMaterials(model, material => {
        if (isMaterialNamed(material, ROAD_MAIN_MATERIAL)) {
            return highlight ? tint.roadMainGlow : tint.roadMain;
        }
        if (isMaterialNamed(material, ROAD_LIGHT_MATERIAL)) {
            return highlight ? tint.roadLightGlow : tint.roadLight;
        }
        if (isMaterialNamed(material, ROAD_DARK_MATERIAL)) {
            return highlight ? tint.roadDarkGlow : tint.roadDark;
        }
        if (highlight && isMaterialNamed(material, ROAD_CURB_MATERIAL)) {
            return longestRoadGoldMaterial;
        }
        return material;
    });
}

function buildingYaw(position: Vector2DLike, offset: number) {
    return ((hashSeed(position.x, position.y, offset) % 1001) / 1000 - 0.5) * 0.30;
}

function addTintedBuildingModel(
    group: THREE.Group,
    template: THREE.Object3D,
    base: THREE.Vector3,
    playerColor: string,
    yaw: number
) {
    const model = cloneModelWithShadows(template);
    tintBuildingModel(model, playerColor);
    model.position.set(base.x, 0, base.z);
    model.rotation.y = yaw;
    group.add(model);
}

function buildTerrain(group: THREE.Group) {
    hexPickMeshes = [];
    for (const hex of props.field.hexes) {
        const hexGroup = new THREE.Group();
        const position = worldAt(hex.position);
        hexGroup.position.copy(position);

        const modelKey = TERRAIN_MODEL_KEYS[hex.type];
        const modelTemplate = modelKey ? hexModelTemplates[modelKey] : undefined;
        if (modelTemplate) {
            const model = cloneModelWithShadows(modelTemplate);
            model.rotation.y = (hashSeed(hex.position.x, hex.position.y, 2) % 6) * (Math.PI / 3);
            hexGroup.add(model);

            const pick = new THREE.Mesh(
                createHexPrismGeometry(1, HEX_HEIGHT),
                invisiblePickMaterial()
            );
            pick.position.y = 0;
            pick.userData.hex = hex;
            hexGroup.add(pick);
            hexPickMeshes.push(pick);
        } else {
            const style = TERRAIN_STYLES[hex.type];
            const prism = addShadowSettings(new THREE.Mesh(
                createHexPrismGeometry(HEX_RADIUS, HEX_HEIGHT),
                [
                    standardMaterial(style.top),
                    standardMaterial('#b99a69')
                ]
            ));
            prism.position.y = 0;
            prism.userData.hex = hex;
            hexGroup.add(prism);
            hexPickMeshes.push(prism);

            const propsGroup = new THREE.Group();
            hexGroup.add(propsGroup);
            buildTerrainProps(hex, propsGroup);
        }

        if (hex.circularNumber > 0) {
            const token = addShadowSettings(new THREE.Mesh(
                new THREE.CylinderGeometry(TOKEN_RADIUS, TOKEN_RADIUS, 0.05, 20),
                standardMaterial('#fff7e6', { roughness: 0.8 })
            ));
            token.position.y = 0.036;
            hexGroup.add(token);

            const decal = new THREE.Mesh(
                new THREE.PlaneGeometry(0.62, 0.62),
                new THREE.MeshBasicMaterial({
                    map: getNumberTexture(hex.circularNumber),
                    transparent: true,
                    depthWrite: false,
                    polygonOffset: true,
                    polygonOffsetFactor: -2
                })
            );
            decal.rotation.x = -Math.PI / 2;
            decal.position.y = 0.064;
            decal.renderOrder = 2;
            hexGroup.add(decal);
        }

        group.add(hexGroup);
    }
}

function buildCoasts(group: THREE.Group) {
    const edgeCounts = new Map<string, { edge: Vector2DLike; hex: CatanTerrainHex; count: number }>();
    for (const hex of props.field.hexes) {
        for (const edge of getHexEdgesPositions(hex.position)) {
            const key = coordinateKey(edge);
            const existing = edgeCounts.get(key);
            if (existing) {
                existing.count++;
            } else {
                edgeCounts.set(key, { edge, hex, count: 1 });
            }
        }
    }

    const boundaryVertices = new Map<string, { x: number; z: number; normals: { x: number; z: number }[] }>();
    const boundaryEdges: { a: string; b: string }[] = [];
    for (const entry of edgeCounts.values()) {
        if (entry.count !== 1) {
            continue;
        }
        const endpoints = getEdgeVerticesPositions(entry.edge);
        if (endpoints.length < 2) {
            continue;
        }
        const a = worldAt(endpoints[0]!);
        const b = worldAt(endpoints[1]!);
        const center = worldAt(entry.hex.position);
        const midX = (a.x + b.x) / 2;
        const midZ = (a.z + b.z) / 2;
        let nx = midX - center.x;
        let nz = midZ - center.z;
        const normalLength = Math.hypot(nx, nz) || 1;
        nx /= normalLength;
        nz /= normalLength;
        const ka = coordinateKey(endpoints[0]!);
        const kb = coordinateKey(endpoints[1]!);
        for (const [key, point] of [[ka, a], [kb, b]] as const) {
            let vertex = boundaryVertices.get(key);
            if (!vertex) {
                vertex = { x: point.x, z: point.z, normals: [] };
                boundaryVertices.set(key, vertex);
            }
            vertex.normals.push({ x: nx, z: nz });
        }
        boundaryEdges.push({ a: ka, b: kb });
    }
    if (boundaryEdges.length === 0) {
        return;
    }

    const offsetDirections = new Map<string, { dx: number; dz: number }>();
    for (const [key, vertex] of boundaryVertices) {
        let sx = 0;
        let sz = 0;
        for (const normal of vertex.normals) {
            sx += normal.x;
            sz += normal.z;
        }
        let sumLength = Math.hypot(sx, sz);
        if (sumLength < 1e-5) {
            sx = vertex.normals[0]!.x;
            sz = vertex.normals[0]!.z;
            sumLength = 1;
        }
        const ux = sx / sumLength;
        const uz = sz / sumLength;
        let minDot = 1;
        for (const normal of vertex.normals) {
            minDot = Math.min(minDot, ux * normal.x + uz * normal.z);
        }
        // Mitered corner: concave bays get a longer corner so every edge keeps the full offset.
        const miter = 1 / Math.max(0.35, minDot);
        offsetDirections.set(key, { dx: ux * miter, dz: uz * miter });
    }

    const ringColors = COAST_PROFILE.map(item => new THREE.Color(item.color));
    const positions: number[] = [];
    const colors: number[] = [];
    const pointAt = (key: string, ringIndex: number) => {
        const vertex = boundaryVertices.get(key)!;
        const offset = offsetDirections.get(key)!;
        const profile = COAST_PROFILE[ringIndex]!;
        const color = ringColors[ringIndex]!;
        const sandVariation = 0.96 + waterHash(Math.round(vertex.x * 100), Math.round(vertex.z * 100)) * 0.08;
        return {
            x: vertex.x + offset.dx * profile.offset,
            y: profile.y,
            z: vertex.z + offset.dz * profile.offset,
            r: color.r * sandVariation,
            g: color.g * sandVariation,
            b: color.b * sandVariation
        };
    };
    type CoastPoint = ReturnType<typeof pointAt>;
    const pushUpwardTriangle = (p0: CoastPoint, p1: CoastPoint, p2: CoastPoint) => {
        // Ensure the triangle winding faces upward (+Y) regardless of edge endpoint order.
        if ((p1.z - p0.z) * (p2.x - p0.x) - (p1.x - p0.x) * (p2.z - p0.z) < 0) {
            [p1, p2] = [p2, p1];
        }
        positions.push(p0.x, p0.y, p0.z, p1.x, p1.y, p1.z, p2.x, p2.y, p2.z);
        colors.push(p0.r, p0.g, p0.b, p1.r, p1.g, p1.b, p2.r, p2.g, p2.b);
    };

    for (const edge of boundaryEdges) {
        for (let ring = 0; ring < COAST_PROFILE.length - 1; ring++) {
            const a0 = pointAt(edge.a, ring);
            const b0 = pointAt(edge.b, ring);
            const a1 = pointAt(edge.a, ring + 1);
            const b1 = pointAt(edge.b, ring + 1);
            pushUpwardTriangle(a0, b0, b1);
            pushUpwardTriangle(a0, b1, a1);
        }
    }

    const geometry = new THREE.BufferGeometry();
    geometry.setAttribute('position', new THREE.Float32BufferAttribute(positions, 3));
    geometry.setAttribute('color', new THREE.Float32BufferAttribute(colors, 3));
    geometry.computeVertexNormals();
    geometry.computeBoundingSphere();
    const material = new THREE.MeshStandardMaterial({
        vertexColors: true,
        flatShading: true,
        roughness: 0.94,
        metalness: 0.0
    });
    const coast = new THREE.Mesh(geometry, material);
    coast.receiveShadow = true;
    group.add(coast);
}

function buildHarbors(group: THREE.Group) {
    const harborBaseTemplate = hexModelTemplates.harborBase;
    for (const harbor of props.field.harbours) {
        const raw = rawWorld(harbor.position);
        const relativeX = raw.x - centerX;
        const relativeZ = raw.z - centerZ;
        let baseX = relativeX;
        let baseZ = relativeZ;
        let dirX = relativeX;
        let dirZ = relativeZ;

        // Align each harbor with its real outer edge and push it beyond the sandy coast.
        const ends = getEdgeVerticesPositions(harbor.position);
        if (ends.length >= 2) {
            const a = worldAt(ends[0]!);
            const b = worldAt(ends[1]!);
            baseX = (a.x + b.x) / 2;
            baseZ = (a.z + b.z) / 2;
            const ex = b.x - a.x;
            const ez = b.z - a.z;
            const edgeLength = Math.hypot(ex, ez) || 1;
            let nx = -ez / edgeLength;
            let nz = ex / edgeLength;
            if (nx * baseX + nz * baseZ < 0) {
                nx = -nx;
                nz = -nz;
            }
            dirX = nx;
            dirZ = nz;
        } else {
            const distance = Math.hypot(relativeX, relativeZ) || 1;
            dirX = relativeX / distance;
            dirZ = relativeZ / distance;
        }

        const anchorX = baseX + dirX * HARBOR_COAST_OFFSET;
        const anchorZ = baseZ + dirZ * HARBOR_COAST_OFFSET;
        const angle = -Math.atan2(dirZ, dirX);

        if (harborBaseTemplate) {
            const harborGroup = new THREE.Group();
            harborGroup.position.set(anchorX, WATER_LEVEL, anchorZ);
            harborGroup.rotation.y = angle;
            harborGroup.add(cloneModelWithShadows(harborBaseTemplate));
            const addonTemplate = hexModelTemplates.harborAddons?.[harbor.type];
            if (addonTemplate) {
                harborGroup.add(cloneModelWithShadows(addonTemplate));
            }
            group.add(harborGroup);
        } else {
            const dock = addShadowSettings(new THREE.Mesh(
                new THREE.BoxGeometry(0.56, 0.07, 0.23),
                standardMaterial('#9a7448')
            ));
            dock.position.set(anchorX + dirX * 0.24, -0.13, anchorZ + dirZ * 0.24);
            dock.rotation.y = angle;
            group.add(dock);

            const dockSide = addShadowSettings(new THREE.Mesh(
                new THREE.BoxGeometry(0.38, 0.055, 0.29),
                standardMaterial('#81603b')
            ));
            dockSide.position.set(anchorX + dirX * 0.43, -0.14, anchorZ + dirZ * 0.43);
            dockSide.rotation.y = angle;
            group.add(dockSide);

            const post = addShadowSettings(new THREE.Mesh(
                new THREE.CylinderGeometry(0.028, 0.035, 0.5, 5),
                standardMaterial('#6d4e30')
            ));
            post.position.set(anchorX + dirX * 0.46, 0.1, anchorZ + dirZ * 0.46);
            group.add(post);
        }

        const sign = new THREE.Sprite(new THREE.SpriteMaterial({
            map: getHarborTexture(harbor.type),
            transparent: true,
            depthWrite: false
        }));
        sign.position.set(anchorX + dirX * 0.48, 0.48, anchorZ + dirZ * 0.48);
        sign.scale.set(0.68, 0.34, 1);
        group.add(sign);
    }
}

function buildStaticBoard(resetView = true) {
    if (!staticGroup || !sunLight) {
        return;
    }
    disposeGroup(staticGroup);
    computeBoardMetrics();
    hexPickMeshes = [];
    sunLight.position.set(-boardRadius * 0.9, boardRadius * 1.9, boardRadius * 1.05);
    sunLight.target.position.set(0, 0, 0);
    sunLight.target.updateMatrixWorld();
    const cameraBounds = boardRadius + 2.2;
    sunLight.shadow.camera.left = -cameraBounds;
    sunLight.shadow.camera.right = cameraBounds;
    sunLight.shadow.camera.top = cameraBounds;
    sunLight.shadow.camera.bottom = -cameraBounds;
    sunLight.shadow.camera.near = 0.5;
    sunLight.shadow.camera.far = boardRadius * 5;
    sunLight.shadow.camera.updateProjectionMatrix();

    buildTerrain(staticGroup);
    buildCoasts(staticGroup);
    buildHarbors(staticGroup);
    rebuildDynamicBoard();
    if (resetView) {
        resetCamera();
    } else {
        renderScene();
    }
}

function waterHash(ix: number, iz: number) {
    let hash = Math.imul(ix | 0, 374761393) ^ Math.imul(iz | 0, 668265263) ^ 0x9e3779b9;
    hash = Math.imul(hash ^ (hash >>> 13), 1274126177);
    hash ^= hash >>> 16;
    return (hash >>> 0) / 4294967295;
}

function waterValueNoise(x: number, z: number) {
    const x0 = Math.floor(x);
    const z0 = Math.floor(z);
    const fx = x - x0;
    const fz = z - z0;
    const sx = fx * fx * (3 - 2 * fx);
    const sz = fz * fz * (3 - 2 * fz);
    const a = waterHash(x0, z0);
    const b = waterHash(x0 + 1, z0);
    const c = waterHash(x0, z0 + 1);
    const d = waterHash(x0 + 1, z0 + 1);
    return (a * (1 - sx) + b * sx) * (1 - sz) + (c * (1 - sx) + d * sx) * sz;
}

function oceanHeightAt(x: number, z: number) {
    const broad = waterValueNoise(x * 0.18 + 7.3, z * 0.18 - 3.1);
    const medium = waterValueNoise(x * 0.42 - 11.7, z * 0.42 + 5.9);
    const fine = waterValueNoise(x * 0.9 + 2.4, z * 0.9 + 13.2);
    const waves = (broad - 0.5) * 0.7 + (medium - 0.5) * 0.24 + (fine - 0.5) * 0.06;
    return WATER_LEVEL + waves * OCEAN_WAVE_AMPLITUDE;
}

function buildOcean() {
    if (!scene) {
        return;
    }
    const palette = WATER_PALETTE.map(color => new THREE.Color(color));
    const radius = OCEAN_HEX_RADIUS;
    const stepX = Math.sqrt(3) * radius;
    const stepZ = 1.5 * radius;
    const maxRow = Math.ceil(OCEAN_RADIUS / stepZ) + 1;
    const maxCol = Math.ceil(OCEAN_RADIUS / stepX) + 1;
    const cornerAngles = Array.from({ length: 6 }, (_, index) => Math.PI / 6 + index * Math.PI / 3);

    const positions: number[] = [];
    const colors: number[] = [];
    const radiusSq = OCEAN_RADIUS * OCEAN_RADIUS;

    for (let row = -maxRow; row <= maxRow; row++) {
        const cz = row * stepZ;
        const rowShift = Math.abs(row % 2) * stepX * 0.5;
        for (let col = -maxCol; col <= maxCol; col++) {
            const cx = col * stepX + rowShift;
            if (cx * cx + cz * cz > radiusSq) {
                continue;
            }

            // Shared corner heights come from smooth noise so neighbouring hexes meet without cracks.
            const centerHeight = oceanHeightAt(cx, cz) + (waterHash(col * 7 + 11, row * 13 - 5) - 0.5) * 0.022;
            const shade = waterValueNoise(cx * 0.13 + 3.7, cz * 0.13 - 8.2);
            const grain = waterHash(col * 5 + 3, row * 11 - 7);
            const crest = ((centerHeight - WATER_LEVEL) / OCEAN_WAVE_AMPLITUDE) * 0.34;
            const tint = Math.min(0.999, Math.max(0, (shade - 0.5) * 1.5 + 0.5 + (grain - 0.5) * 0.36 + crest));
            const color = palette[Math.floor(tint * palette.length)]!;
            const corners = cornerAngles.map(angle => {
                const vx = cx + Math.cos(angle) * radius;
                const vz = cz + Math.sin(angle) * radius;
                return { x: vx, y: oceanHeightAt(vx, vz), z: vz };
            });

            // Six triangles fanning out from the hex centre; winding faces upward (+Y).
            // Each triangle is stored with its own colour so the low-poly facets read clearly
            // while all six facets of a cell still share the same blue family.
            for (let k = 0; k < 6; k++) {
                const a = corners[(k + 1) % 6]!;
                const b = corners[k]!;
                const relief = centerHeight - (a.y + b.y) * 0.5;
                const facetNoise = waterHash(col * 31 + k * 17 + 5, row * 23 - k * 11 - 3);
                const facetShade = 1 + (facetNoise - 0.5) * 0.14 + Math.max(-0.06, Math.min(0.06, relief * 4.5));
                const r = Math.min(1, Math.max(0, color.r * facetShade));
                const g = Math.min(1, Math.max(0, color.g * facetShade));
                const bl = Math.min(1, Math.max(0, color.b * facetShade));
                positions.push(cx, centerHeight, cz, a.x, a.y, a.z, b.x, b.y, b.z);
                colors.push(r, g, bl, r, g, bl, r, g, bl);
            }
        }
    }

    const geometry = new THREE.BufferGeometry();
    geometry.setAttribute('position', new THREE.Float32BufferAttribute(positions, 3));
    geometry.setAttribute('color', new THREE.Float32BufferAttribute(colors, 3));
    geometry.computeVertexNormals();
    geometry.computeBoundingSphere();

    const material = new THREE.MeshStandardMaterial({
        vertexColors: true,
        flatShading: true,
        roughness: 0.6,
        metalness: 0.03
    });
    const ocean = new THREE.Mesh(geometry, material);
    ocean.receiveShadow = true;
    scene.add(ocean);
}

function buildRoads(group: THREE.Group) {
    const longestKeys = new Set(props.longestRoad.map(road => coordinateKey(road.position)));
    const roadTemplate = hexModelTemplates.road;
    for (const road of props.field.roads) {
        const player = props.players.find(item => item.userId === road.playerId);
        if (!player) {
            continue;
        }
        const ends = getEdgeVerticesPositions(road.position);
        if (ends.length < 2) {
            continue;
        }
        const a = worldAt(ends[0]!);
        const b = worldAt(ends[1]!);
        const dx = b.x - a.x;
        const dz = b.z - a.z;
        const length = Math.hypot(dx, dz) || 1;
        const angle = -Math.atan2(dz, dx);
        const midX = (a.x + b.x) / 2;
        const midZ = (a.z + b.z) / 2;
        const isLongest = longestKeys.has(coordinateKey(road.position));

        if (roadTemplate) {
            const model = cloneModelWithShadows(roadTemplate);
            tintRoadModel(model, player.color, isLongest);
            model.position.set(midX, 0.01, midZ);
            model.rotation.y = angle;
            group.add(model);
            continue;
        }

        const color = new THREE.Color(player.color);
        const barMaterial = isLongest
            ? standardMaterial('#ffd04a', {
                roughness: 0.35,
                metalness: 0.2,
                emissive: new THREE.Color('#ffae1a'),
                emissiveIntensity: 0.55
            })
            : standardMaterial(color);
        const bar = addShadowSettings(new THREE.Mesh(
            new THREE.BoxGeometry(length * 0.76, 0.085, 0.16),
            barMaterial
        ));
        bar.position.set(midX, 0.052, midZ);
        bar.rotation.y = angle;
        group.add(bar);
    }
}

function buildBuildings(group: THREE.Group) {
    const settlementTemplate = hexModelTemplates.settlement;
    const cityTemplate = hexModelTemplates.city;
    for (const intersection of props.field.intersections) {
        const base = worldAt(intersection.position);
        for (const object of intersection.intersectionObjects) {
            const player = props.players.find(item => item.userId === object.playerId);
            if (!player) {
                continue;
            }
            const bodyColor = new THREE.Color(player.color);
            const roofColor = bodyColor.clone().multiplyScalar(0.76);

            if (object.type === CatanIntersectionObjectType.SETTLEMENT) {
                if (settlementTemplate) {
                    addTintedBuildingModel(
                        group,
                        settlementTemplate,
                        base,
                        player.color,
                        buildingYaw(intersection.position, 41)
                    );
                    continue;
                }
                const body = addShadowSettings(new THREE.Mesh(
                    new THREE.BoxGeometry(0.22, 0.17, 0.22),
                    standardMaterial(bodyColor)
                ));
                body.position.set(base.x, 0.085, base.z);
                group.add(body);

                const roof = addShadowSettings(new THREE.Mesh(
                    new THREE.ConeGeometry(0.19, 0.15, 4),
                    standardMaterial(roofColor)
                ));
                roof.position.set(base.x, 0.245, base.z);
                roof.rotation.y = Math.PI / 4;
                group.add(roof);
            } else {
                if (cityTemplate) {
                    addTintedBuildingModel(
                        group,
                        cityTemplate,
                        base,
                        player.color,
                        buildingYaw(intersection.position, 59)
                    );
                    continue;
                }
                const body = addShadowSettings(new THREE.Mesh(
                    new THREE.BoxGeometry(0.3, 0.2, 0.25),
                    standardMaterial(bodyColor)
                ));
                body.position.set(base.x, 0.1, base.z);
                group.add(body);

                const roof = addShadowSettings(new THREE.Mesh(
                    new THREE.ConeGeometry(0.235, 0.14, 4),
                    standardMaterial(roofColor)
                ));
                roof.position.set(base.x, 0.27, base.z);
                roof.rotation.y = Math.PI / 4;
                group.add(roof);

                const tower = addShadowSettings(new THREE.Mesh(
                    new THREE.BoxGeometry(0.15, 0.32, 0.15),
                    standardMaterial(bodyColor)
                ));
                tower.position.set(base.x + 0.085, 0.16, base.z + 0.065);
                group.add(tower);

                const towerRoof = addShadowSettings(new THREE.Mesh(
                    new THREE.ConeGeometry(0.13, 0.14, 4),
                    standardMaterial(roofColor)
                ));
                towerRoof.position.set(base.x + 0.085, 0.39, base.z + 0.065);
                towerRoof.rotation.y = Math.PI / 4;
                group.add(towerRoof);
            }
        }
    }
}

function buildRobber(group: THREE.Group) {
    const position = worldAt(props.field.robberPos);
    const base = addShadowSettings(new THREE.Mesh(
        new THREE.CylinderGeometry(0.2, 0.24, 0.08, 6),
        standardMaterial('#24322b')
    ));
    base.position.set(position.x, 0.04, position.z);
    group.add(base);

    const body = addShadowSettings(new THREE.Mesh(
        new THREE.CylinderGeometry(0.12, 0.22, 0.42, 6),
        standardMaterial('#2d3d34')
    ));
    body.position.set(position.x, 0.29, position.z);
    group.add(body);

    const head = addShadowSettings(new THREE.Mesh(
        new THREE.IcosahedronGeometry(0.13, 0),
        standardMaterial('#3a4b41')
    ));
    head.position.set(position.x, 0.61, position.z);
    group.add(head);
}

function buildHighlights(group: THREE.Group) {
    edgePickMeshes = [];
    vertexPickMeshes = [];

    for (const vertex of highlightedVertices.value) {
        const position = worldAt(vertex);
        const occupied = props.field.intersections.some(intersection =>
            intersection.position.x === vertex.x && intersection.position.y === vertex.y &&
            intersection.intersectionObjects.length > 0
        );
        const marker = new THREE.Mesh(
            new THREE.OctahedronGeometry(0.12, 0),
            standardMaterial('#8bf0c8', {
                emissive: new THREE.Color('#1fbf8f'),
                emissiveIntensity: 0.8,
                roughness: 0.35
            })
        );
        if (occupied) {
            marker.scale.set(1.2, 0.8, 1.2);
            marker.position.set(position.x, 0.55, position.z);
            const badge = new THREE.Mesh(
                new THREE.RingGeometry(0.18, 0.24, 6),
                new THREE.MeshBasicMaterial({
                    color: '#70efbc',
                    transparent: true,
                    opacity: 0.88,
                    side: THREE.DoubleSide,
                    depthWrite: false
                })
            );
            badge.rotation.x = -Math.PI / 2;
            badge.position.set(position.x, 0.045, position.z);
            badge.renderOrder = 1;
            group.add(badge);
        } else {
            marker.scale.set(1, 0.55, 1);
            marker.position.set(position.x, 0.085, position.z);
        }
        group.add(marker);

        const pick = new THREE.Mesh(
            new THREE.CylinderGeometry(0.3, 0.3, 0.9, 6),
            invisiblePickMaterial()
        );
        pick.position.set(position.x, 0.4, position.z);
        pick.userData.kind = 'vertex';
        pick.userData.position = vertex;
        group.add(pick);
        vertexPickMeshes.push(pick);
    }

    for (const edge of highlightedEdges.value) {
        const ends = getEdgeVerticesPositions(edge);
        if (ends.length < 2) {
            continue;
        }
        const a = worldAt(ends[0]!);
        const b = worldAt(ends[1]!);
        const dx = b.x - a.x;
        const dz = b.z - a.z;
        const length = Math.hypot(dx, dz) || 1;
        const angle = -Math.atan2(dz, dx);

        const marker = new THREE.Mesh(
            new THREE.BoxGeometry(length * 0.86, 0.055, 0.12),
            standardMaterial('#8bf0c8', {
                emissive: new THREE.Color('#1fbf8f'),
                emissiveIntensity: 0.8,
                roughness: 0.35
            })
        );
        marker.position.set((a.x + b.x) / 2, 0.075, (a.z + b.z) / 2);
        marker.rotation.y = angle;
        group.add(marker);

        const pick = new THREE.Mesh(
            new THREE.BoxGeometry(length * 0.96, 0.38, 0.3),
            invisiblePickMaterial()
        );
        pick.position.set((a.x + b.x) / 2, 0.19, (a.z + b.z) / 2);
        pick.rotation.y = angle;
        pick.userData.kind = 'edge';
        pick.userData.position = edge;
        group.add(pick);
        edgePickMeshes.push(pick);
    }
}

function buildDiceHighlights(group: THREE.Group) {
    if (props.allDiceValue === 0) {
        return;
    }
    for (const hex of props.field.hexes) {
        if (hex.circularNumber !== props.allDiceValue) {
            continue;
        }
        const position = worldAt(hex.position);
        const ring = new THREE.Mesh(
            new THREE.RingGeometry(0.37, 0.45, 6),
            new THREE.MeshBasicMaterial({
                color: '#70efbc',
                transparent: true,
                opacity: 0.88,
                side: THREE.DoubleSide,
                depthWrite: false
            })
        );
        ring.rotation.x = -Math.PI / 2;
        ring.position.set(position.x, 0.075, position.z);
        ring.renderOrder = 1;
        group.add(ring);
    }
}

function rebuildDynamicBoard() {
    if (!dynamicGroup) {
        return;
    }
    disposeGroup(dynamicGroup);
    buildRoads(dynamicGroup);
    buildBuildings(dynamicGroup);
    buildRobber(dynamicGroup);
    buildHighlights(dynamicGroup);
    buildDiceHighlights(dynamicGroup);
}

function disposeGroup(group: THREE.Group) {
    group.traverse(object => {
        if (object.userData.externalAsset) {
            return;
        }
        const mesh = object as THREE.Mesh;
        if (mesh.geometry) {
            mesh.geometry.dispose();
        }
        const materials = Array.isArray(mesh.material) ? mesh.material : [mesh.material];
        for (const material of materials) {
            if (material) {
                material.dispose();
            }
        }
    });
    group.clear();
}

function createLights(scene3: THREE.Scene) {
    const hemisphere = new THREE.HemisphereLight(0xfff4e4, 0x3b5560, 1.45);
    scene3.add(hemisphere);

    const sun = new THREE.DirectionalLight(0xfff1dd, 2.15);
    sun.castShadow = true;
    sun.shadow.mapSize.set(1024, 1024);
    sun.shadow.bias = -0.0007;
    sun.shadow.normalBias = 0.025;
    scene3.add(sun);
    scene3.add(sun.target);
    sunLight = sun;
}

function renderScene() {
    if (renderRequestId !== null) {
        window.cancelAnimationFrame(renderRequestId);
        renderRequestId = null;
    }
    if (!renderer || !scene || !camera) {
        return;
    }
    renderer.render(scene, camera);
}

function requestRender() {
    // High-polling mice can fire many pointermove events per frame; render the latest camera once per frame.
    if (renderRequestId !== null) {
        return;
    }
    renderRequestId = window.requestAnimationFrame(() => {
        renderRequestId = null;
        if (renderer && scene && camera) {
            renderer.render(scene, camera);
        }
    });
}

function computeMinZoomDistance(aspect: number) {
    const fov = camera?.fov ?? 38;
    const halfTan = Math.tan(THREE.MathUtils.degToRad(fov) / 2);
    const safeAspect = Math.max(0.1, aspect || 1);
    return Math.max(
        TWO_HEX_MIN_ZOOM_WIDTH / (2 * halfTan * safeAspect),
        TWO_HEX_MIN_ZOOM_HEIGHT / (2 * halfTan)
    );
}

function updateZoomLimits() {
    if (!camera || !controls) {
        return;
    }
    controls.minDistance = computeMinZoomDistance(camera.aspect);
}

function handleControlsChange() {
    if (controls && camera) {
        // Keep panning within the board area so the field cannot be dragged out of view.
        const maxPan = Math.max(1.25, boardRadius * PAN_LIMIT_FACTOR);
        const tx = controls.target.x;
        const tz = controls.target.z;
        const panDistance = Math.hypot(tx, tz);
        if (panDistance > maxPan) {
            const scale = maxPan / panDistance;
            const nx = tx * scale;
            const nz = tz * scale;
            const shiftX = nx - tx;
            const shiftZ = nz - tz;
            controls.target.x = nx;
            controls.target.z = nz;
            camera.position.x += shiftX;
            camera.position.z += shiftZ;
        }
    }
    requestRender();
}

function resetCamera() {
    if (!camera || !controls) {
        return;
    }
    const aspect = camera.aspect || 1;
    const verticalFov = THREE.MathUtils.degToRad(camera.fov);
    const fitHeightDistance = boardRadius / Math.tan(verticalFov / 2);
    const fitWidthDistance = boardRadius / (Math.tan(verticalFov / 2) * aspect);
    const distance = Math.max(fitHeightDistance, fitWidthDistance) * 0.84;
    const polar = 0.82;
    const target = new THREE.Vector3(0, 0.05, 0);
    camera.position.set(0, Math.cos(polar) * distance, Math.sin(polar) * distance);
    camera.lookAt(target);
    controls.target.copy(target);
    controls.maxDistance = distance * 1.45;
    updateZoomLimits();
    controls.minPolarAngle = 0;
    controls.maxPolarAngle = 1.16;
    controls.minAzimuthAngle = -Infinity;
    controls.maxAzimuthAngle = Infinity;
    controls.update();
    renderScene();
}

function handleResize() {
    const host = hostRef.value;
    if (!host || !renderer || !camera) {
        return;
    }
    const width = Math.max(1, host.clientWidth);
    const height = Math.max(1, host.clientHeight);
    renderer.setSize(width, height, false);
    camera.aspect = width / height;
    camera.updateProjectionMatrix();
    if (!cameraInitialized) {
        cameraInitialized = true;
        resetCamera();
    } else {
        updateZoomLimits();
        controls?.update();
        renderScene();
    }
}

function pickAt(clientX: number, clientY: number) {
    if (!renderer || !camera || !raycaster) {
        return;
    }
    const rect = renderer.domElement.getBoundingClientRect();
    if (rect.width === 0 || rect.height === 0) {
        return;
    }
    const pointer = new THREE.Vector2(
        ((clientX - rect.left) / rect.width) * 2 - 1,
        -((clientY - rect.top) / rect.height) * 2 + 1
    );
    raycaster.setFromCamera(pointer, camera);
    const targets: THREE.Object3D[] = [...vertexPickMeshes, ...edgePickMeshes, ...hexPickMeshes];
    const hits = raycaster.intersectObjects(targets, false);
    for (const hit of hits) {
        const kind = hit.object.userData.kind as string | undefined;
        if (kind === 'vertex') {
            emit('intersectionOverlayClick', hit.object.userData.position as Vector2D);
            return;
        }
        if (kind === 'edge') {
            emit('roadOverlayClick', hit.object.userData.position as Vector2D);
            return;
        }
        const hex = hit.object.userData.hex as CatanTerrainHex | undefined;
        if (hex) {
            emit('hexClick', hex);
            return;
        }
    }
}

function getTwoFingerMetrics() {
    if (twoFingerTouches.size !== 2) {
        return null;
    }
    const [first, second] = [...twoFingerTouches.values()];
    const dx = second!.x - first!.x;
    const dy = second!.y - first!.y;
    return {
        angle: Math.atan2(dy, dx),
        distance: Math.hypot(dx, dy),
        midX: (first!.x + second!.x) / 2,
        midY: (first!.y + second!.y) / 2
    };
}

function syncTwoFingerBaseline() {
    const metrics = getTwoFingerMetrics();
    twoFingerAngle = metrics?.angle ?? null;
    twoFingerDistance = metrics?.distance ?? null;
    twoFingerMidX = metrics?.midX ?? null;
    twoFingerMidY = metrics?.midY ?? null;
}

function handlePointerDown(event: PointerEvent) {
    activePointers.add(event.pointerId);
    if (event.pointerType === 'touch') {
        twoFingerTouches.set(event.pointerId, { x: event.clientX, y: event.clientY });
        syncTwoFingerBaseline();
    }
    if ((event.pointerType === 'mouse' && event.button !== 0) || activePointers.size > 1) {
        pointerDown = null;
        return;
    }
    pointerDown = { x: event.clientX, y: event.clientY, pointerId: event.pointerId };
}

function handlePointerMove(event: PointerEvent) {
    if (!pointerDown || pointerDown.pointerId !== event.pointerId) {
        return;
    }
    if (Math.hypot(event.clientX - pointerDown.x, event.clientY - pointerDown.y) > TAP_MOVE_TOLERANCE) {
        pointerDown = null;
    }
}

function handlePointerUp(event: PointerEvent) {
    activePointers.delete(event.pointerId);
    if (!pointerDown || pointerDown.pointerId !== event.pointerId) {
        return;
    }
    const deltaX = event.clientX - pointerDown.x;
    const deltaY = event.clientY - pointerDown.y;
    pointerDown = null;
    if (!props.interactive || activePointers.size > 0 || Math.hypot(deltaX, deltaY) > TAP_MOVE_TOLERANCE) {
        return;
    }
    pickAt(event.clientX, event.clientY);
}

function handlePointerCancel(event: PointerEvent) {
    activePointers.delete(event.pointerId);
    pointerDown = null;
}

function handleWindowPointerEnd(event: PointerEvent) {
    // Extra fingers are not pointer-captured by OrbitControls and may be lifted outside the canvas.
    activePointers.delete(event.pointerId);
    if (twoFingerTouches.delete(event.pointerId)) {
        syncTwoFingerBaseline();
    }
}

function handleWindowPointerMove(event: PointerEvent) {
    const point = twoFingerTouches.get(event.pointerId);
    if (!point) {
        return;
    }
    point.x = event.clientX;
    point.y = event.clientY;
    const metrics = getTwoFingerMetrics();
    if (!metrics) {
        syncTwoFingerBaseline();
        return;
    }
    if (twoFingerAngle === null || twoFingerDistance === null || twoFingerMidX === null || twoFingerMidY === null) {
        syncTwoFingerBaseline();
        return;
    }

    // Two-finger gesture:
    //  - twist -> orbit around the vertical axis (like rotating a phone map);
    //  - pinch/spread -> zoom;
    //  - move both fingers down/up -> tilt the camera (top-down <-> lower view);
    //  - move both fingers sideways -> horizontal pan. One-finger pan still handles full 2D panning.
    let angleDelta = metrics.angle - twoFingerAngle;
    angleDelta = Math.atan2(Math.sin(angleDelta), Math.cos(angleDelta));
    twoFingerAngle = metrics.angle;

    const previousDistance = Math.max(1, twoFingerDistance);
    const distance = Math.max(1, metrics.distance);
    const distanceRatio = distance / previousDistance;
    twoFingerDistance = distance;

    const panDX = metrics.midX - twoFingerMidX;
    const panDY = metrics.midY - twoFingerMidY;
    twoFingerMidX = metrics.midX;
    twoFingerMidY = metrics.midY;

    if (!controls) {
        return;
    }

    if (Math.abs(distanceRatio - 1) > 0.0005) {
        if (distanceRatio > 1) {
            controls.dollyIn(1 / distanceRatio);
        } else {
            controls.dollyOut(distanceRatio);
        }
    }
    if (Math.abs(panDX) > 0.01) {
        controls.pan(panDX * controls.panSpeed, 0);
    }
    if (Math.abs(panDY) > 0.01) {
        const height = Math.max(1, renderer?.domElement.clientHeight ?? 1);
        // Dragging down lowers the view toward top-down, matching mouse rotation direction.
        controls.rotateUp((panDY / height) * Math.PI * 0.8);
    }
    if (Math.abs(angleDelta) > 0.0001) {
        // Positive screen angle change is clockwise; increasing OrbitControls azimuth turns the scene
        // clockwise too, so rotateLeft receives the negated delta.
        controls.rotateLeft(-angleDelta);
    }
}

function cleanupTextures() {
    numberTextures.forEach(texture => texture.dispose());
    numberTextures.clear();
    harborTextures.forEach(texture => texture.dispose());
    harborTextures.clear();
}

function cleanupPlayerTints() {
    playerTints.forEach(tint => {
        tint.wall.dispose();
        tint.roof.dispose();
        tint.roadMain.dispose();
        tint.roadLight.dispose();
        tint.roadDark.dispose();
        tint.roadMainGlow.dispose();
        tint.roadLightGlow.dispose();
        tint.roadDarkGlow.dispose();
    });
    playerTints.clear();
}

onMounted(() => {
    const host = hostRef.value;
    if (!host) {
        return;
    }
    try {
        renderer = new THREE.WebGLRenderer({
            antialias: true,
            alpha: false,
            powerPreference: 'high-performance'
        });
    } catch {
        emit('unavailable');
        return;
    }

    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
    renderer.shadowMap.enabled = true;
    renderer.shadowMap.type = THREE.PCFShadowMap;
    renderer.outputColorSpace = THREE.SRGBColorSpace;
    renderer.domElement.className = 'catan-3d-canvas';
    host.appendChild(renderer.domElement);
    textureAnisotropy = Math.min(renderer.capabilities.getMaxAnisotropy(), 8);

    scene = new THREE.Scene();
    scene.background = new THREE.Color(OCEAN_HORIZON_COLOR);
    scene.fog = new THREE.Fog(OCEAN_HORIZON_COLOR, 30, 48);
    camera = new THREE.PerspectiveCamera(38, 1, 0.1, 100);
    camera.position.set(0, 7, 8);

    raycaster = new THREE.Raycaster();
    controls = new OrbitControls(camera, renderer.domElement);
    controls.enablePan = true;
    // Pan in the horizontal board plane instead of the screen plane so the target height stays fixed.
    controls.screenSpacePanning = false;
    controls.enableDamping = false;
    controls.rotateSpeed = 0.55;
    controls.zoomSpeed = 0.8;
    controls.panSpeed = 0.9;
    controls.mouseButtons = {
        LEFT: THREE.MOUSE.ROTATE,
        MIDDLE: THREE.MOUSE.DOLLY,
        RIGHT: THREE.MOUSE.PAN
    };
    // One finger pans. Two-finger gestures are handled by our own tracker: twist rotates around
    // the vertical axis, pinch zooms, vertical drag tilts and horizontal drag pans sideways.
    controls.touches = {
        ONE: THREE.TOUCH.PAN,
        TWO: null
    };
    controls.addEventListener('change', handleControlsChange);

    createLights(scene);
    buildOcean();

    staticGroup = new THREE.Group();
    dynamicGroup = new THREE.Group();
    scene.add(staticGroup);
    scene.add(dynamicGroup);

    renderer.domElement.addEventListener('pointerdown', handlePointerDown);
    renderer.domElement.addEventListener('pointermove', handlePointerMove);
    renderer.domElement.addEventListener('pointerup', handlePointerUp);
    renderer.domElement.addEventListener('pointercancel', handlePointerCancel);
    window.addEventListener('pointermove', handleWindowPointerMove);
    window.addEventListener('pointerup', handleWindowPointerEnd);
    window.addEventListener('pointercancel', handleWindowPointerEnd);

    mounted = true;
    resizeObserver = new ResizeObserver(handleResize);
    resizeObserver.observe(host);
    handleResize();
    buildStaticBoard();

    void loadHexModelTemplates().then(templates => {
        if (!mounted || Object.keys(templates).length === 0) {
            return;
        }
        hexModelTemplates = templates;
        buildStaticBoard(false);
    });
});

watch(terrainSignature, () => {
    if (mounted) {
        buildStaticBoard();
    }
});

watch(dynamicSignature, () => {
    if (mounted) {
        rebuildDynamicBoard();
        renderScene();
    }
});

onUnmounted(() => {
    mounted = false;
    resizeObserver?.disconnect();
    resizeObserver = null;
    if (renderer) {
        renderer.domElement.removeEventListener('pointerdown', handlePointerDown);
        renderer.domElement.removeEventListener('pointermove', handlePointerMove);
        renderer.domElement.removeEventListener('pointerup', handlePointerUp);
        renderer.domElement.removeEventListener('pointercancel', handlePointerCancel);
        window.removeEventListener('pointermove', handleWindowPointerMove);
        window.removeEventListener('pointerup', handleWindowPointerEnd);
        window.removeEventListener('pointercancel', handleWindowPointerEnd);
    }
    controls?.dispose();
    controls = null;
    if (staticGroup) {
        disposeGroup(staticGroup);
        staticGroup = null;
    }
    if (dynamicGroup) {
        disposeGroup(dynamicGroup);
        dynamicGroup = null;
    }
    cleanupTextures();
    cleanupPlayerTints();
    if (scene) {
        scene.traverse(object => {
            if (object.userData.externalAsset) {
                return;
            }
            const mesh = object as THREE.Mesh;
            if (mesh.geometry) {
                mesh.geometry.dispose();
            }
            const materials = Array.isArray(mesh.material) ? mesh.material : [mesh.material];
            for (const material of materials) {
                if (material) {
                    material.dispose();
                }
            }
        });
        scene = null;
    }
    if (renderer) {
        renderer.dispose();
        renderer.domElement.remove();
        renderer = null;
    }
    if (renderRequestId !== null) {
        window.cancelAnimationFrame(renderRequestId);
        renderRequestId = null;
    }
    camera = null;
    sunLight = null;
    raycaster = null;
    hexPickMeshes = [];
    edgePickMeshes = [];
    vertexPickMeshes = [];
    pointerDown = null;
    activePointers.clear();
    twoFingerTouches.clear();
    twoFingerAngle = null;
    twoFingerDistance = null;
    twoFingerMidX = null;
    twoFingerMidY = null;
});

defineExpose({ resetCamera });
</script>

<style scoped>
.catan-3d-host {
    position: absolute;
    inset: 0;
    overflow: hidden;
}

.catan-3d-host :deep(.catan-3d-canvas) {
    display: block;
    width: 100%;
    height: 100%;
    touch-action: none;
    cursor: grab;
}

.catan-3d-host :deep(.catan-3d-canvas:active) {
    cursor: grabbing;
}
</style>
