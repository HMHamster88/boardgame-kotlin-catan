<template>
    <canvas ref="canvasRef" class="dice-canvas" :style="canvasStyle" aria-hidden="true"></canvas>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue';

type Vec3 = [number, number, number];

interface FaceDefinition {
    value: number
    corners: [Vec3, Vec3, Vec3, Vec3]
}

const props = defineProps({
    result: {
        type: Number,
        default: 1
    },
    color: {
        type: String,
        default: '#ee3232'
    },
    size: {
        type: Number,
        default: 40
    }
});

const HALF = 0.5;
const CAMERA_DISTANCE = 3.2;
const SPIN_SPEED_X = 380;
const SPIN_SPEED_Y = 520;
const SETTLE_DURATION = 420;
const PIP_RADIUS_LOCAL = 5.2 / 60;
const LIGHT_DIRECTION = normalize([-0.35, 0.55, 0.76]);

const faces: FaceDefinition[] = [
    {
        value: 1,
        corners: [[-HALF, HALF, HALF], [HALF, HALF, HALF], [HALF, -HALF, HALF], [-HALF, -HALF, HALF]]
    },
    {
        value: 2,
        corners: [[-HALF, HALF, -HALF], [HALF, HALF, -HALF], [HALF, HALF, HALF], [-HALF, HALF, HALF]]
    },
    {
        value: 3,
        corners: [[HALF, HALF, HALF], [HALF, HALF, -HALF], [HALF, -HALF, -HALF], [HALF, -HALF, HALF]]
    },
    {
        value: 4,
        corners: [[-HALF, HALF, -HALF], [-HALF, HALF, HALF], [-HALF, -HALF, HALF], [-HALF, -HALF, -HALF]]
    },
    {
        value: 5,
        corners: [[-HALF, -HALF, HALF], [HALF, -HALF, HALF], [HALF, -HALF, -HALF], [-HALF, -HALF, -HALF]]
    },
    {
        value: 6,
        corners: [[HALF, HALF, -HALF], [-HALF, HALF, -HALF], [-HALF, -HALF, -HALF], [HALF, -HALF, -HALF]]
    }
];

const pipLayouts: Record<number, [number, number][]> = {
    1: [[30, 30]],
    2: [[18, 18], [42, 42]],
    3: [[17, 17], [30, 30], [43, 43]],
    4: [[18, 18], [42, 18], [18, 42], [42, 42]],
    5: [[17, 17], [43, 17], [30, 30], [17, 43], [43, 43]],
    6: [[18, 16], [42, 16], [18, 30], [42, 30], [18, 44], [42, 44]]
};

const orientations: Record<number, { x: number, y: number }> = {
    1: { x: 0, y: 0 },
    2: { x: 90, y: 0 },
    3: { x: 0, y: -90 },
    4: { x: 0, y: 90 },
    5: { x: -90, y: 0 },
    6: { x: 0, y: 180 }
};

const canvasRef = ref<HTMLCanvasElement | null>(null);
const rotation = { x: 0, y: 0 };

let animationFrame: number | null = null;
let mounted = false;

const slotSize = computed(() => props.size + 12);

const canvasStyle = computed(() => ({
    width: `${slotSize.value}px`,
    height: `${slotSize.value}px`
}));

function normalize(value: Vec3): Vec3 {
    const length = Math.hypot(value[0], value[1], value[2]) || 1;
    return [value[0] / length, value[1] / length, value[2] / length];
}

function normalizeAngle(angle: number) {
    return ((angle % 360) + 360) % 360;
}

function orientationFor(result: number) {
    return orientations[result] ?? orientations[1]!;
}

function pipsFor(value: number) {
    return pipLayouts[value] ?? pipLayouts[1]!;
}

function parseColor(color: string): [number, number, number] {
    const match = /^#?([0-9a-f]{3}|[0-9a-f]{6})$/i.exec(color.trim());
    if (!match) {
        return [238, 50, 50];
    }
    let hex = match[1]!;
    if (hex.length === 3) {
        hex = hex.split('').map(char => char + char).join('');
    }
    return [
        parseInt(hex.slice(0, 2), 16),
        parseInt(hex.slice(2, 4), 16),
        parseInt(hex.slice(4, 6), 16)
    ];
}

function rotatePoint(point: Vec3, rx: number, ry: number): Vec3 {
    const [x, y, z] = point;
    const cosY = Math.cos(ry);
    const sinY = Math.sin(ry);
    const x1 = x * cosY + z * sinY;
    const z1 = -x * sinY + z * cosY;
    const cosX = Math.cos(rx);
    const sinX = Math.sin(rx);
    return [
        x1,
        y * cosX - z1 * sinX,
        y * sinX + z1 * cosX
    ];
}

function projectPoint(point: Vec3, rx: number, ry: number) {
    const [x, y, z] = rotatePoint(point, rx, ry);
    const factor = CAMERA_DISTANCE / (CAMERA_DISTANCE - z);
    return [x * factor, y * factor, z] as Vec3;
}

function bilinear(corners: [Vec3, Vec3, Vec3, Vec3], u: number, v: number): Vec3 {
    const [tl, tr, br, bl] = corners;
    const w00 = (1 - u) * (1 - v);
    const w10 = u * (1 - v);
    const w11 = u * v;
    const w01 = (1 - u) * v;
    return [
        tl[0] * w00 + tr[0] * w10 + br[0] * w11 + bl[0] * w01,
        tl[1] * w00 + tr[1] * w10 + br[1] * w11 + bl[1] * w01,
        tl[2] * w00 + tr[2] * w10 + br[2] * w11 + bl[2] * w01
    ];
}

function subtract(a: Vec3, b: Vec3): Vec3 {
    return [a[0] - b[0], a[1] - b[1], a[2] - b[2]];
}

function cross(a: Vec3, b: Vec3): Vec3 {
    return [
        a[1] * b[2] - a[2] * b[1],
        a[2] * b[0] - a[0] * b[2],
        a[0] * b[1] - a[1] * b[0]
    ];
}

function dot(a: Vec3, b: Vec3) {
    return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
}

function draw() {
    const canvas = canvasRef.value;
    if (!canvas) {
        return;
    }
    const context = canvas.getContext('2d');
    if (!context) {
        return;
    }

    const box = slotSize.value;
    const dpr = window.devicePixelRatio || 1;
    const pixelSize = Math.round(box * dpr);
    if (canvas.width !== pixelSize || canvas.height !== pixelSize) {
        canvas.width = pixelSize;
        canvas.height = pixelSize;
    }
    context.setTransform(dpr, 0, 0, dpr, 0, 0);
    context.clearRect(0, 0, box, box);

    const center = box / 2;
    const rx = rotation.x * Math.PI / 180;
    const ry = rotation.y * Math.PI / 180;

    const corners = faces.flatMap(face => face.corners.map(corner => projectPoint(corner, rx, ry)));
    let maxExtent = 0;
    for (const projected of corners) {
        maxExtent = Math.max(maxExtent, Math.abs(projected[0]), Math.abs(projected[1]));
    }
    const fitScale = (props.size / 2) / (maxExtent || 1);
    const toScreen = (projected: Vec3) => [
        center + projected[0] * fitScale,
        center - projected[1] * fitScale
    ] as [number, number];

    const baseColor = parseColor(props.color);
    const visibleFaces = faces.map(face => {
        const rotated = face.corners.map(corner => rotatePoint(corner, rx, ry));
        const faceCenter: Vec3 = [
            (rotated[0]![0] + rotated[1]![0] + rotated[2]![0] + rotated[3]![0]) / 4,
            (rotated[0]![1] + rotated[1]![1] + rotated[2]![1] + rotated[3]![1]) / 4,
            (rotated[0]![2] + rotated[1]![2] + rotated[2]![2] + rotated[3]![2]) / 4
        ];
        let normal = cross(subtract(rotated[1]!, rotated[0]!), subtract(rotated[3]!, rotated[0]!));
        if (dot(normal, faceCenter) < 0) {
            normal = [-normal[0], -normal[1], -normal[2]];
        }
        normal = normalize(normal);
        const projected = face.corners.map(corner => projectPoint(corner, rx, ry));
        const depth = projected.reduce((sum, point) => sum + point[2], 0) / 4;
        return { face, projected, normal, depth };
    }).filter(item => item.normal[2] > 0.001)
        .sort((a, b) => a.depth - b.depth);

    for (const item of visibleFaces) {
        const brightness = 0.74 + 0.26 * Math.max(0, dot(item.normal, LIGHT_DIRECTION));
        const shaded = baseColor.map(channel => Math.round(Math.min(255, channel * brightness)));
        context.beginPath();
        const points = item.projected.map(toScreen);
        context.moveTo(points[0]![0], points[0]![1]);
        for (let index = 1; index < points.length; index++) {
            context.lineTo(points[index]![0], points[index]![1]);
        }
        context.closePath();
        context.fillStyle = `rgb(${shaded[0]}, ${shaded[1]}, ${shaded[2]})`;
        context.fill();
        context.lineWidth = 0.85;
        context.lineJoin = 'round';
        context.strokeStyle = 'rgba(0, 0, 0, .18)';
        context.stroke();

        const eps = 0.002;
        for (const pip of pipsFor(item.face.value)) {
            const u = pip[0] / 60;
            const v = pip[1] / 60;
            const pipProjected = projectPoint(bilinear(item.face.corners, u, v), rx, ry);
            const pipScreen = toScreen(pipProjected);
            const duProjected = projectPoint(bilinear(item.face.corners, u + eps, v), rx, ry);
            const dvProjected = projectPoint(bilinear(item.face.corners, u, v + eps), rx, ry);
            const duScreen = toScreen(duProjected);
            const dvScreen = toScreen(dvProjected);
            const duX = (duScreen[0] - pipScreen[0]) / eps;
            const duY = (duScreen[1] - pipScreen[1]) / eps;
            const dvX = (dvScreen[0] - pipScreen[0]) / eps;
            const dvY = (dvScreen[1] - pipScreen[1]) / eps;

            context.save();
            context.transform(duX, duY, dvX, dvY, pipScreen[0], pipScreen[1]);
            context.beginPath();
            context.arc(0, 0, PIP_RADIUS_LOCAL, 0, Math.PI * 2);
            context.fillStyle = 'rgba(42, 42, 42, .92)';
            context.fill();
            context.restore();
        }
    }
}

function stopAnimation() {
    if (animationFrame !== null) {
        cancelAnimationFrame(animationFrame);
        animationFrame = null;
    }
}

function startSpin() {
    stopAnimation();
    let lastTime = performance.now();
    const step = (now: number) => {
        const deltaSeconds = Math.min((now - lastTime) / 1000, 0.05);
        lastTime = now;
        rotation.x = normalizeAngle(rotation.x + SPIN_SPEED_X * deltaSeconds);
        rotation.y = normalizeAngle(rotation.y + SPIN_SPEED_Y * deltaSeconds);
        draw();
        animationFrame = requestAnimationFrame(step);
    };
    animationFrame = requestAnimationFrame(step);
}

function settleTo(result: number) {
    stopAnimation();
    const target = orientationFor(result);
    const startX = rotation.x;
    const startY = rotation.y;
    const endX = startX + normalizeAngle(target.x - startX);
    const endY = startY + normalizeAngle(target.y - startY);
    const startedAt = performance.now();

    const step = (now: number) => {
        const progress = Math.min(1, (now - startedAt) / SETTLE_DURATION);
        const eased = 1 - Math.pow(1 - progress, 3);
        rotation.x = startX + (endX - startX) * eased;
        rotation.y = startY + (endY - startY) * eased;
        if (progress < 1) {
            draw();
            animationFrame = requestAnimationFrame(step);
        } else {
            rotation.x = target.x;
            rotation.y = target.y;
            animationFrame = null;
            draw();
        }
    };
    animationFrame = requestAnimationFrame(step);
}

watch(() => props.result, value => {
    if (!mounted) {
        return;
    }
    if (value === 0) {
        startSpin();
    } else {
        settleTo(value);
    }
});

watch(() => [props.color, props.size], () => {
    if (mounted) {
        draw();
    }
});

onMounted(() => {
    mounted = true;
    const target = orientationFor(props.result);
    rotation.x = target.x;
    rotation.y = target.y;
    if (props.result === 0) {
        startSpin();
    } else {
        draw();
    }
});

onUnmounted(() => {
    mounted = false;
    stopAnimation();
});
</script>

<style scoped>
.dice-canvas {
    display: block;
    flex: 0 0 auto;
}
</style>
