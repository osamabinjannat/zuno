/** Every picture of Zuno the app and website use. Angles are in radians. */
const poses = {};
// Turning the head: 0 looks left, 3 straight ahead, 6 right.
for (let i = 0; i < 7; i++) {
  const t = (i - 3) / 3;
  const turn = { yaw: 0.42 * t, look: [0.015 + 0.03 * t, 0] };
  poses[`happy_${i}`] = { ...turn, arms: [-0.6, -0.6] };
  poses[`blink_${i}`] = { ...turn, arms: [-0.6, -0.6], eyes: 1 };
  poses[`working_${i}`] = { yaw: 0.5 * t, look: [0.02 + 0.055 * t, -0.02], mouth: 2, arms: [0.1 + 0.35 * t, 0.1 - 0.35 * t], glow: 1 };
}
// Cheering, arms going up.
for (let i = 0; i < 4; i++) poses[`excited_${i}`] = { eyes: 2, mouth: 1, glow: 1, arms: [0.35 + 0.3 * i, 0.35 + 0.3 * i], squash: 0.97 + 0.02 * i };
for (let i = 0; i < 3; i++) poses[`sad_${i}`] = { yaw: 0.16 * (i - 1), eyes: 4, mouth: 3, look: [0, -0.05], arms: [-1.1, -1.1], droop: 1, squash: 0.94, pitch: 0.08 };
poses.sleepy_0 = { eyes: 3, mouth: 4, arms: [-1, -1], droop: 0.8, squash: 0.92, roll: 0.07 };
// One full turn (five quick taps).
for (let i = 0; i < 12; i++) poses[`spin_${String(i).padStart(2, "0")}`] = { yaw: (i / 12) * 2 * Math.PI, eyes: 2, mouth: 1, glow: 1, arms: [0.6, 0.6] };
poses.wave = { arms: [-0.6, 0.95], yaw: -0.12, glow: 1 };
poses.mark = { scene: 1, yaw: 0.32, pitch: 0.12 };
export { poses };
