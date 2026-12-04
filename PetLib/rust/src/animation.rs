use glam::Vec3;

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum AnimationId {
    /// 待机
    Idle,
    /// 行走
    Walking,
}

/// 单帧动画姿态
/// 所有欧拉角为绝对值，弧度 (x, y, z)，XYZ 序，原始 GLTF 基
#[derive(Clone, Copy)]
pub struct AnimFrame {
    /// 躯干方块欧拉旋转。
    pub body_rot: Vec3,
    /// 头部欧拉旋转。
    pub head_rot: Vec3,
    /// 双臂欧拉旋转 [左, 右]。
    pub arms: [Vec3; 2],
    /// 双腿欧拉旋转 [左, 右]。
    pub legs: [Vec3; 2],
    /// 躯干方块位置增量。
    pub body_pos: Vec3,
    /// 头部位置增量（仅 y）。
    pub head_pos: f32,
    /// 披风欧拉 x。
    pub cape_x: f32,
    /// 披风欧拉 z。
    /// None 表示不触碰骨架当前值。
    pub cape_z: Option<f32>,
}

impl AnimFrame {
    /// resetJoints 等价的静止姿态
    pub fn rest() -> Self {
        Self {
            cape_x: std::f32::consts::PI * 0.06,
            cape_z: Some(0.),
            ..Self::default()
        }
    }

    /// 静止姿态且披风 z 不写
    pub fn rest_with_open_cape() -> Self {
        let mut rest = Self::rest();
        rest.cape_z = None;
        rest
    }
}

impl Default for AnimFrame {
    fn default() -> Self {
        Self {
            body_rot: Vec3::ZERO,
            head_rot: Vec3::ZERO,
            arms: [Vec3::ZERO; 2],
            legs: [Vec3::ZERO; 2],
            body_pos: Vec3::ZERO,
            head_pos: 0.,
            cape_x: 0.,
            cape_z: Some(0.),
        }
    }
}

/// 行走动画的整周期(秒):头/臂/腿/披风各正弦分量周期的最小公倍数。
/// 累计时间按此回绕,避免长时运行后的 f32 相位精度损失。
pub(crate) const WALKING_PERIOD: f32 = 15. * std::f32::consts::PI;

/// t 为累计动画时间（秒，已含速度缩放）。
pub(crate) fn evaluate_walking(t: f32) -> AnimFrame {
    walking(t * 8.)
}

/// 行走动画，移植 skinview3d 的 WalkingAnimation
/// https://github.com/bs-community/skinview3d/blob/9b8d22d/src/animation.ts#L153
/// 欧拉为原始 GLTF 基(x/z 相对 skinview3d 渲染基取反)。
fn walking(t: f32) -> AnimFrame {
    const ARM_Z: f32 = std::f32::consts::PI * 0.02;
    AnimFrame {
        body_rot: Vec3::ZERO,
        head_rot: Vec3::new(-(t / 5.).sin() * 0.1, (t / 4.).sin() * 0.2, 0.),
        arms: [
            Vec3::new(
                -(t + std::f32::consts::PI).sin() * 0.5,
                0.,
                -(t.cos() * 0.03 + ARM_Z),
            ),
            Vec3::new(
                -t.sin() * 0.5,
                0.,
                -((t + std::f32::consts::PI).cos() * 0.03 - ARM_Z),
            ),
        ],
        legs: [
            Vec3::new(-t.sin() * 0.5, 0., 0.),
            Vec3::new(-(t + std::f32::consts::PI).sin() * 0.5, 0., 0.),
        ],
        body_pos: Vec3::ZERO,
        head_pos: 0.,
        cape_x: (t / 1.5).sin() * 0.06 + std::f32::consts::PI * 0.06,
        cape_z: None,
    }
}

/// 程序化随机动作数量：待机 2（另有模型自带 3 个，共 5）、舞蹈 5、表情 5
pub(crate) const PROC_COUNT: usize = 12;

/// 程序化动作时长（秒）
pub(crate) fn proc_duration(kind: usize) -> f32 {
    match kind {
        0 => 4.,
        1 => 3.5,
        2..=6 => 4.,
        _ => 3.,
    }
}

fn lerp3(a: Vec3, b: Vec3, k: f32) -> Vec3 {
    a + (b - a) * k
}

impl AnimFrame {
    fn lerp(&self, to: &AnimFrame, k: f32) -> AnimFrame {
        AnimFrame {
            body_rot: lerp3(self.body_rot, to.body_rot, k),
            head_rot: lerp3(self.head_rot, to.head_rot, k),
            arms: [lerp3(self.arms[0], to.arms[0], k), lerp3(self.arms[1], to.arms[1], k)],
            legs: [lerp3(self.legs[0], to.legs[0], k), lerp3(self.legs[1], to.legs[1], k)],
            body_pos: lerp3(self.body_pos, to.body_pos, k),
            head_pos: self.head_pos + (to.head_pos - self.head_pos) * k,
            cape_x: self.cape_x + (to.cape_x - self.cape_x) * k,
            cape_z: Some(0.),
        }
    }
}

/// 程序化动作：t 为动作已播秒数；首尾 0.4 秒从/回到静止姿态平滑过渡。
/// 欧拉为原始 GLTF 基：手臂前举为负 x，左臂外展为负 z、右臂外展为正 z，
/// 躯干前倾为正 x（见 walking）。
pub(crate) fn evaluate_procedural(kind: usize, t: f32) -> AnimFrame {
    use std::f32::consts::{PI, TAU};
    let d = proc_duration(kind);
    let edge = (t / 0.4).min((d - t) / 0.4).clamp(0., 1.);
    let env = edge * edge * (3. - 2. * edge);
    let rest = AnimFrame::rest();
    let mut f = rest;
    let w = |hz: f32| (t * TAU * hz).sin();
    match kind {
        // 环顾
        0 => {
            f.head_rot = Vec3::new(0.05, w(0.5) * 0.7, 0.);
            f.body_rot.y = w(0.5) * 0.15;
        }
        // 伸懒腰：双臂举过头顶，身体后仰
        1 => {
            f.arms = [Vec3::new(-2.9, 0., -0.25), Vec3::new(-2.9, 0., 0.25)];
            f.body_rot.x = -0.1 + w(1.) * 0.03;
            f.head_rot.x = -0.25;
        }
        // 蹦跳舞：双臂交替上举、整体弹跳
        2 => {
            let s = w(1.5);
            f.body_pos.y = (t * TAU * 1.5).sin().abs() * 2.5;
            f.arms = [Vec3::new(-1.9 - s * 0.9, 0., -0.3), Vec3::new(-1.9 + s * 0.9, 0., 0.3)];
            f.legs = [Vec3::new(-0.35 * s, 0., 0.), Vec3::new(0.35 * s, 0., 0.)];
            f.head_rot.z = s * 0.15;
        }
        // 迪斯科指天：左右交替
        3 => {
            let s = w(1.);
            let r = s.max(0.);
            let l = (-s).max(0.);
            f.arms = [Vec3::new(-0.3 - l * 2.4, 0., -0.15 - l * 0.5), Vec3::new(-0.3 - r * 2.4, 0., 0.15 + r * 0.5)];
            f.body_rot.z = s * 0.15;
            f.body_rot.y = s * 0.2;
            f.legs = [Vec3::new(0., 0., -0.12 + s * 0.12), Vec3::new(0., 0., 0.12 + s * 0.12)];
        }
        // 扭腰：双臂平举随身体摆动
        4 => {
            let s = w(1.25);
            f.body_rot.y = s * 0.6;
            f.head_rot.y = -s * 0.5;
            f.arms = [Vec3::new(-0.2, 0., -1.2 - s * 0.3), Vec3::new(-0.2, 0., 1.2 - s * 0.3)];
            f.legs = [Vec3::new(0., 0., -0.1), Vec3::new(0., 0., 0.1)];
            f.body_pos.y = (t * TAU * 2.5).sin().abs() * 1.0;
        }
        // 机械舞：0.25 秒一拍的直角动作
        5 => {
            let beat = (t * 4.).floor() as i32;
            let a = if beat % 2 == 0 { 1. } else { 0. };
            let b = 1. - a;
            let turn = match beat % 4 { 0 => -0.5, 1 => 0., 2 => 0.5, _ => 0. };
            f.arms = [Vec3::new(-PI / 2. * a, 0., -PI / 2. * b), Vec3::new(-PI / 2. * b, 0., PI / 2. * a)];
            f.head_rot.y = turn;
            f.body_rot.y = turn * 0.4;
        }
        // 甩手舞：双臂同向大幅甩动，胯部反向
        6 => {
            let s = w(1.5);
            f.arms = [Vec3::new(-0.3, 0., -0.9 * s - 0.3), Vec3::new(-0.3, 0., -0.9 * s + 0.3)];
            f.body_rot.z = -s * 0.3;
            f.legs = [Vec3::new(0., 0., 0.), Vec3::new(0., 0., 0.)];
            f.body_pos.y = (t * TAU * 3.).sin().abs() * 0.8;
        }
        // 挥手
        7 => {
            f.arms[1] = Vec3::new(-2.6, 0., 0.5 + w(2.5) * 0.45);
            f.head_rot.z = 0.1;
            f.head_rot.y = -0.2;
        }
        // 拍手
        8 => {
            let k = 0.5 + 0.5 * w(3.);
            f.arms = [Vec3::new(-1.35, 0., 0.45 * (1. - k)), Vec3::new(-1.35, 0., -0.45 * (1. - k))];
            f.head_rot.x = 0.1;
        }
        // 欢呼跳跃
        9 => {
            let hop = (t * TAU * 1.5).sin().abs();
            f.body_pos.y = hop * 4.;
            f.arms = [Vec3::new(-2.9, 0., -0.4), Vec3::new(-2.9, 0., 0.4)];
            f.legs = [Vec3::new(0., 0., -0.2), Vec3::new(0., 0., 0.2)];
            f.cape_x += hop * 0.3;
        }
        // 鞠躬：停一拍再起身
        10 => {
            let k = ((t / d) * PI).sin().max(0.).sqrt();
            f.body_rot.x = 0.9 * k;
            f.head_rot.x = 0.2 * k;
            f.arms = [Vec3::new(0.4 * k, 0., -0.1), Vec3::new(0.4 * k, 0., 0.1)];
            f.cape_x += 0.5 * k;
        }
        // 耸肩摇头
        _ => {
            let s = w(2.);
            f.head_rot.y = s * 0.5;
            f.arms = [Vec3::new(-0.5, 0., -0.6), Vec3::new(-0.5, 0., 0.6)];
            f.body_pos.y = 0.6 * (0.5 + 0.5 * w(1.));
        }
    }
    rest.lerp(&f, env)
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::pose::{flip_quat, rotation};
    use glam::Quat;

    /// 旧渲染基(换基前)的行走公式,仅测试用:作为共轭映射校验的参照。
    fn walking_reference(t: f32) -> AnimFrame {
        const ARM_Z: f32 = std::f32::consts::PI * 0.02;
        AnimFrame {
            body_rot: Vec3::ZERO,
            head_rot: Vec3::new((t / 5.).sin() * 0.1, (t / 4.).sin() * 0.2, 0.),
            arms: [
                Vec3::new(
                    (t + std::f32::consts::PI).sin() * 0.5,
                    0.,
                    t.cos() * 0.03 + ARM_Z,
                ),
                Vec3::new(
                    t.sin() * 0.5,
                    0.,
                    (t + std::f32::consts::PI).cos() * 0.03 - ARM_Z,
                ),
            ],
            legs: [
                Vec3::new(t.sin() * 0.5, 0., 0.),
                Vec3::new((t + std::f32::consts::PI).sin() * 0.5, 0., 0.),
            ],
            body_pos: Vec3::ZERO,
            head_pos: 0.,
            cape_x: (t / 1.5).sin() * 0.06 + std::f32::consts::PI * 0.06,
            cape_z: None,
        }
    }

    /// 换基校验:原始 GLTF 基的新公式必须与旧渲染基公式呈 180°Y 共轭,
    /// 保证行走观感与换基前逐帧一致。
    #[test]
    fn walking_matches_conjugated_reference() {
        let conj = |q: Quat| flip_quat(q).normalize();
        let rot = |e: Vec3| rotation(e.x, e.y, e.z);
        // 同旋判定:归一化四元数点积绝对值 ≈ 1(双覆盖取 abs)。
        // 不用 angle_between:f32 点积舍入到 ≥1 时 acos 会产生 NaN。
        let same = |a: Quat, b: Quat| (a.normalize().dot(b.normalize()).abs() - 1.).abs() < 1e-5;
        for i in 0..240 {
            let t = i as f32 / 30.;
            let new = evaluate_walking(t);
            let old = walking_reference(t * 8.);
            for j in 0..2 {
                assert!(
                    same(rot(new.arms[j]), conj(rot(old.arms[j]))),
                    "arm {j} at {t}"
                );
                assert!(
                    same(rot(new.legs[j]), conj(rot(old.legs[j]))),
                    "leg {j} at {t}"
                );
            }
            assert!(same(rot(new.head_rot), conj(rot(old.head_rot))));
            assert!(same(rot(new.body_rot), conj(rot(old.body_rot))));
            // 披风欧拉的取反已被组合里的 Ry(π) 吸收,换基前后同值
            assert!((new.cape_x - old.cape_x).abs() < 1e-5);
        }
    }

    /// 整周期处与起点姿态一致:骨架可安全地按该周期回绕累计时间
    #[test]
    fn walking_wraps_seamlessly_at_full_period() {
        let a = evaluate_walking(0.);
        let b = evaluate_walking(WALKING_PERIOD);
        for j in 0..2 {
            assert!(a.arms[j].abs_diff_eq(b.arms[j], 1e-3), "arm {j}");
            assert!(a.legs[j].abs_diff_eq(b.legs[j], 1e-3), "leg {j}");
        }
        assert!(a.head_rot.abs_diff_eq(b.head_rot, 1e-3));
        assert!((a.cape_x - b.cape_x).abs() < 1e-3);
    }

    /// 程序化动作首尾必须落回静止姿态，否则播完会瞬间跳变
    #[test]
    fn procedural_starts_and_ends_at_rest() {
        let rest = AnimFrame::rest();
        for k in 0..PROC_COUNT {
            for t in [0., proc_duration(k)] {
                let f = evaluate_procedural(k, t);
                assert!(f.body_rot.abs_diff_eq(rest.body_rot, 1e-4), "kind {k} body");
                assert!(f.head_rot.abs_diff_eq(rest.head_rot, 1e-4), "kind {k} head");
                assert!(f.body_pos.abs_diff_eq(rest.body_pos, 1e-4), "kind {k} pos");
                for j in 0..2 {
                    assert!(f.arms[j].abs_diff_eq(rest.arms[j], 1e-4), "kind {k} arm {j}");
                    assert!(f.legs[j].abs_diff_eq(rest.legs[j], 1e-4), "kind {k} leg {j}");
                }
                assert!((f.cape_x - rest.cape_x).abs() < 1e-4, "kind {k} cape");
            }
        }
    }

    #[test]
    fn walking_is_periodic() {
        let period = std::f32::consts::TAU / 8.;
        let a = evaluate_walking(13.7);
        let b = evaluate_walking(13.7 + period);
        assert!(a.arms[0].abs_diff_eq(b.arms[0], 0.0001));
        assert!(a.legs[1].abs_diff_eq(b.legs[1], 0.0001));
    }

    #[test]
    fn walking_arms_oppose_legs() {
        // t = π/2 时左腿前摆最大,左臂应后摆(反相);原始基下前摆为负 x。
        let f = evaluate_walking(std::f32::consts::FRAC_PI_2 / 8.);
        assert!(f.legs[0].x < -0.4);
        assert!(f.arms[0].x > 0.4);
    }

    #[test]
    fn walking_uses_absolute_z_without_rest_splay() {
        // 行走时手臂 z 分量是绝对值(约 ±0.093 弧度内),不含站姿外张。
        for i in 0..240 {
            let f = evaluate_walking(i as f32 / 60.);
            assert!(f.arms[0].z.abs() < 0.1, "{}", f.arms[0].z);
            assert!(f.arms[1].z.abs() < 0.1);
        }
    }
}
