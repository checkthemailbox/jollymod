//! The little matrix maths the models need, written the way JOML's calls read in the Fabric version: each turn or move
//! applies before what was there.

/// A turn and a move: three rows of a 4 by 4 matrix.
#[derive(Clone, Copy)]
pub struct Mat(pub [[f32; 4]; 3]);

impl Mat {
    pub const ONE: Mat = Mat([[1.0, 0.0, 0.0, 0.0], [0.0, 1.0, 0.0, 0.0], [0.0, 0.0, 1.0, 0.0]]);

    pub fn mul(&self, o: &Mat) -> Mat {
        Mat(std::array::from_fn(|r| {
            std::array::from_fn(|c| {
                let sum: f32 = (0..3).map(|k| self.0[r][k] * o.0[k][c]).sum();
                sum + if c == 3 { self.0[r][3] } else { 0.0 }
            })
        }))
    }

    pub fn translate(self, x: f32, y: f32, z: f32) -> Mat {
        self.mul(&Mat([[1.0, 0.0, 0.0, x], [0.0, 1.0, 0.0, y], [0.0, 0.0, 1.0, z]]))
    }

    /// By an angle in radians.
    pub fn x(self, a: f32) -> Mat {
        let (s, c) = a.sin_cos();
        self.mul(&Mat([[1.0, 0.0, 0.0, 0.0], [0.0, c, -s, 0.0], [0.0, s, c, 0.0]]))
    }

    pub fn y(self, a: f32) -> Mat {
        let (s, c) = a.sin_cos();
        self.mul(&Mat([[c, 0.0, s, 0.0], [0.0, 1.0, 0.0, 0.0], [-s, 0.0, c, 0.0]]))
    }

    pub fn z(self, a: f32) -> Mat {
        let (s, c) = a.sin_cos();
        self.mul(&Mat([[c, -s, 0.0, 0.0], [s, c, 0.0, 0.0], [0.0, 0.0, 1.0, 0.0]]))
    }

    pub fn point(&self, p: [f32; 3]) -> [f32; 3] {
        std::array::from_fn(|r| self.0[r][0] * p[0] + self.0[r][1] * p[1] + self.0[r][2] * p[2] + self.0[r][3])
    }
}

/// The turns of a rig's bones: `rotateX` and so on of the Fabric version's quaternions.
pub struct Turns(pub Vec<Mat>);

impl Turns {
    pub fn new(bones: usize) -> Turns {
        Turns(vec![Mat::ONE; bones])
    }

    pub fn x(&mut self, bone: usize, a: f32) -> &mut Turns {
        self.0[bone] = self.0[bone].x(a);
        self
    }

    pub fn y(&mut self, bone: usize, a: f32) -> &mut Turns {
        self.0[bone] = self.0[bone].y(a);
        self
    }

    pub fn z(&mut self, bone: usize, a: f32) -> &mut Turns {
        self.0[bone] = self.0[bone].z(a);
        self
    }
}

pub fn lerp(t: f32, a: f32, b: f32) -> f32 {
    a + (b - a) * t
}

/// An angle in degrees between -180 and 180.
pub fn wrap(a: f32) -> f32 {
    (a + 180.0).rem_euclid(360.0) - 180.0
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn turns_apply_before_what_was_there() {
        let near = |a: [f32; 3], b: [f32; 3]| (0..3).all(|i| (a[i] - b[i]).abs() < 1e-5);
        let quarter = std::f32::consts::FRAC_PI_2;
        assert!(near(Mat::ONE.translate(1.0, 0.0, 0.0).z(quarter).point([1.0, 0.0, 0.0]), [1.0, 1.0, 0.0]));
        assert!(near(Mat::ONE.x(quarter).point([0.0, 1.0, 0.0]), [0.0, 0.0, 1.0]));
        assert!(near(Mat::ONE.y(quarter).point([0.0, 0.0, 1.0]), [1.0, 0.0, 0.0]));
        assert_eq!(wrap(270.0), -90.0);
    }
}
