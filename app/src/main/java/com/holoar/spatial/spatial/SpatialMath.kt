package com.holoar.spatial.spatial

import com.holoar.spatial.model.Quat
import com.holoar.spatial.model.SpatialPose
import com.holoar.spatial.model.Vec3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin 3D spatial math for ray-mesh intersection (Flat Quad & Curved Cylindrical Arc),
 * quaternion pose composition, magnetic Wall-Snap / Desk-Tilt solving, and Gaze-Follow smoothing.
 */
object SpatialMath {

    const val DEFAULT_SCREEN_WIDTH_METERS = 1.28f
    const val DEFAULT_SCREEN_HEIGHT_METERS = 0.72f
    const val BEZEL_HEIGHT_METERS = 0.075f
    const val MAX_CURVE_SWEEP_RAD = (PI * 0.55).toFloat() // ~99 degrees wrap at curvature = 1.0

    data class Ray(
        val origin: Vec3,
        val direction: Vec3
    )

    enum class HitRegion {
        VIEWPORT,
        TITLE_BEZEL
    }

    data class ScreenHitResult(
        val windowId: String,
        val region: HitRegion,
        val u: Float,
        val v: Float,
        val distanceAlongRay: Float,
        val worldHitPoint: Vec3
    )

    data class DetectedPlaneCandidate(
        val id: String,
        val center: Vec3,
        val normal: Vec3,
        val isVertical: Boolean,
        val extentX: Float,
        val extentZ: Float
    )

    data class SnapOutcome(
        val pose: SpatialPose,
        val snappedToWall: Boolean,
        val snappedToDesk: Boolean,
        val targetLabel: String
    )

    operator fun Vec3.plus(other: Vec3): Vec3 = Vec3(x + other.x, y + other.y, z + other.z)
    operator fun Vec3.minus(other: Vec3): Vec3 = Vec3(x - other.x, y - other.y, z - other.z)
    operator fun Vec3.times(scalar: Float): Vec3 = Vec3(x * scalar, y * scalar, z * scalar)

    fun dot(a: Vec3, b: Vec3): Float = a.x * b.x + a.y * b.y + a.z * b.z

    fun cross(a: Vec3, b: Vec3): Vec3 = Vec3(
        x = a.y * b.z - a.z * b.y,
        y = a.z * b.x - a.x * b.z,
        z = a.x * b.y - a.y * b.x
    )

    fun length(v: Vec3): Float = sqrt(v.x * v.x + v.y * v.y + v.z * v.z)

    fun normalize(v: Vec3): Vec3 {
        val len = length(v)
        return if (len > 1e-6f) Vec3(v.x / len, v.y / len, v.z / len) else Vec3(0f, 0f, 1f)
    }

    fun lerp(a: Vec3, b: Vec3, t: Float): Vec3 {
        val clamped = t.coerceIn(0f, 1f)
        return Vec3(
            x = a.x + (b.x - a.x) * clamped,
            y = a.y + (b.y - a.y) * clamped,
            z = a.z + (b.z - a.z) * clamped
        )
    }

    fun normalizeQuat(q: Quat): Quat {
        val norm = sqrt(q.x * q.x + q.y * q.y + q.z * q.z + q.w * q.w)
        return if (norm > 1e-6f) {
            Quat(q.x / norm, q.y / norm, q.z / norm, q.w / norm)
        } else {
            Quat(0f, 0f, 0f, 1f)
        }
    }

    fun conjugate(q: Quat): Quat = Quat(-q.x, -q.y, -q.z, q.w)

    fun multiplyQuat(a: Quat, b: Quat): Quat = normalizeQuat(
        Quat(
            x = a.w * b.x + a.x * b.w + a.y * b.z - a.z * b.y,
            y = a.w * b.y - a.x * b.z + a.y * b.w + a.z * b.x,
            z = a.w * b.z + a.x * b.y - a.y * b.x + a.z * b.w,
            w = a.w * b.w - a.x * b.x - a.y * b.y - a.z * b.z
        )
    )

    fun rotateVector(q: Quat, v: Vec3): Vec3 {
        val u = Vec3(q.x, q.y, q.z)
        val s = q.w
        val uv = cross(u, v)
        val uuv = cross(u, uv)
        return v + ((uv * (2f * s)) + (uuv * 2f))
    }

    fun slerp(a: Quat, b: Quat, t: Float): Quat {
        val clamped = t.coerceIn(0f, 1f)
        var target = normalizeQuat(b)
        val src = normalizeQuat(a)
        var cosHalfTheta = src.x * target.x + src.y * target.y + src.z * target.z + src.w * target.w
        if (cosHalfTheta < 0f) {
            target = Quat(-target.x, -target.y, -target.z, -target.w)
            cosHalfTheta = -cosHalfTheta
        }
        if (cosHalfTheta > 0.9995f) {
            return normalizeQuat(
                Quat(
                    src.x + (target.x - src.x) * clamped,
                    src.y + (target.y - src.y) * clamped,
                    src.z + (target.z - src.z) * clamped,
                    src.w + (target.w - src.w) * clamped
                )
            )
        }
        val halfTheta = acos(cosHalfTheta.coerceIn(-1f, 1f))
        val sinHalfTheta = sqrt(max(1e-6f, 1f - cosHalfTheta * cosHalfTheta))
        val ratioA = sin((1f - clamped) * halfTheta) / sinHalfTheta
        val ratioB = sin(clamped * halfTheta) / sinHalfTheta
        return normalizeQuat(
            Quat(
                src.x * ratioA + target.x * ratioB,
                src.y * ratioA + target.y * ratioB,
                src.z * ratioA + target.z * ratioB,
                src.w * ratioA + target.w * ratioB
            )
        )
    }

    /**
     * Constructs a quaternion whose local +Z points along [forwardDir] and local +Y aligns with [worldUp].
     */
    fun lookRotation(forwardDir: Vec3, worldUp: Vec3 = Vec3(0f, 1f, 0f)): Quat {
        val f = normalize(forwardDir)
        var r = cross(worldUp, f)
        if (length(r) < 1e-4f) {
            r = cross(Vec3(0f, 0f, 1f), f)
        }
        r = normalize(r)
        val u = cross(f, r)
        return matrixToQuaternion(
            m00 = r.x, m01 = u.x, m02 = f.x,
            m10 = r.y, m11 = u.y, m12 = f.y,
            m20 = r.z, m21 = u.z, m22 = f.z
        )
    }

    /**
     * Levels a pose upright around world Y while keeping its horizontal facing direction.
     */
    fun levelUpright(pose: SpatialPose): SpatialPose {
        val forward = rotateVector(pose.rotation, Vec3(0f, 0f, 1f))
        val flatForward = normalize(Vec3(forward.x, 0f, forward.z))
        val leveled = if (length(flatForward) > 1e-4f) {
            lookRotation(flatForward, Vec3(0f, 1f, 0f))
        } else {
            Quat(0f, 0f, 0f, 1f)
        }
        return pose.copy(rotation = leveled)
    }

    fun eulerDegreesToQuat(pitchDeg: Float, yawDeg: Float, rollDeg: Float): Quat {
        val p = Math.toRadians(pitchDeg.toDouble()).toFloat() * 0.5f
        val y = Math.toRadians(yawDeg.toDouble()).toFloat() * 0.5f
        val r = Math.toRadians(rollDeg.toDouble()).toFloat() * 0.5f
        val cp = cos(p)
        val sp = sin(p)
        val cy = cos(y)
        val sy = sin(y)
        val cr = cos(r)
        val sr = sin(r)
        return normalizeQuat(
            Quat(
                w = cr * cp * cy + sr * sp * sy,
                x = sr * cp * cy - cr * sp * sy,
                y = cr * sp * cy + sr * cp * sy,
                z = cr * cp * sy - sr * sp * cy
            )
        )
    }

    /**
     * Builds a column-major 4x4 matrix suitable for Filament's TransformManager.setTransform().
     */
    fun poseToColumnMajorMatrix(pose: SpatialPose, uniformScale: Float): FloatArray {
        val q = normalizeQuat(pose.rotation)
        val xx = q.x * q.x
        val yy = q.y * q.y
        val zz = q.z * q.z
        val xy = q.x * q.y
        val xz = q.x * q.z
        val yz = q.y * q.z
        val wx = q.w * q.x
        val wy = q.w * q.y
        val wz = q.w * q.z

        val m00 = (1f - 2f * (yy + zz)) * uniformScale
        val m10 = (2f * (xy + wz)) * uniformScale
        val m20 = (2f * (xz - wy)) * uniformScale

        val m01 = (2f * (xy - wz)) * uniformScale
        val m11 = (1f - 2f * (xx + zz)) * uniformScale
        val m21 = (2f * (yz + wx)) * uniformScale

        val m02 = (2f * (xz + wy)) * uniformScale
        val m12 = (2f * (yz - wx)) * uniformScale
        val m22 = (1f - 2f * (xx + yy)) * uniformScale

        return floatArrayOf(
            m00, m10, m20, 0f,
            m01, m11, m21, 0f,
            m02, m12, m22, 0f,
            pose.position.x, pose.position.y, pose.position.z, 1f
        )
    }

    /**
     * Evaluates local surface point & inward normal for the curved-to-flat screen mesh.
     * [u] in [0, 1] left -> right, [vTouch] in [0, 1] top -> bottom.
     */
    fun sampleScreenSurface(
        u: Float,
        vTouch: Float,
        curvature: Float,
        widthMeters: Float = DEFAULT_SCREEN_WIDTH_METERS,
        heightMeters: Float = DEFAULT_SCREEN_HEIGHT_METERS
    ): Pair<Vec3, Vec3> {
        val c = curvature.coerceIn(0f, 1f)
        val y = (0.5f - vTouch) * heightMeters
        if (c < 0.001f) {
            val x = (u - 0.5f) * widthMeters
            return Vec3(x, y, 0f) to Vec3(0f, 0f, 1f)
        }
        val theta = c * MAX_CURVE_SWEEP_RAD
        val radius = widthMeters / theta
        val alpha = (u - 0.5f) * theta
        val x = radius * sin(alpha)
        val z = radius * (1f - cos(alpha))
        val normal = normalize(Vec3(-sin(alpha), 0f, cos(alpha)))
        return Vec3(x, y, z) to normal
    }

    /**
     * Intersects a world-space [ray] against a browser window's curved/flat screen AND top bezel.
     * Returns UV coordinates in [0, 1] where (0,0) is top-left of the viewport, or null if missed.
     */
    fun intersectScreen(
        windowId: String,
        ray: Ray,
        pose: SpatialPose,
        scale: Float,
        curvature: Float,
        widthMeters: Float = DEFAULT_SCREEN_WIDTH_METERS,
        heightMeters: Float = DEFAULT_SCREEN_HEIGHT_METERS
    ): ScreenHitResult? {
        val safeScale = max(0.1f, scale)
        val invRot = conjugate(normalizeQuat(pose.rotation))
        val localOrigin = rotateVector(invRot, ray.origin - pose.position) * (1f / safeScale)
        val localDir = normalize(rotateVector(invRot, ray.direction))

        val c = curvature.coerceIn(0f, 1f)
        val halfH = heightMeters * 0.5f
        val bezelTop = halfH + BEZEL_HEIGHT_METERS

        if (c < 0.001f) {
            if (abs(localDir.z) < 1e-5f) return null
            val tLocal = -localOrigin.z / localDir.z
            if (tLocal <= 0f) return null
            val hitLocal = localOrigin + (localDir * tLocal)
            val u = (hitLocal.x / widthMeters) + 0.5f
            if (u < 0f || u > 1f) return null

            if (hitLocal.y in -halfH..halfH) {
                val v = 0.5f - (hitLocal.y / heightMeters)
                val worldHit = pose.position + rotateVector(pose.rotation, hitLocal * safeScale)
                return ScreenHitResult(
                    windowId = windowId,
                    region = HitRegion.VIEWPORT,
                    u = u.coerceIn(0f, 1f),
                    v = v.coerceIn(0f, 1f),
                    distanceAlongRay = tLocal * safeScale,
                    worldHitPoint = worldHit
                )
            }
            if (hitLocal.y in halfH..bezelTop) {
                val worldHit = pose.position + rotateVector(pose.rotation, hitLocal * safeScale)
                return ScreenHitResult(
                    windowId = windowId,
                    region = HitRegion.TITLE_BEZEL,
                    u = u.coerceIn(0f, 1f),
                    v = 0f,
                    distanceAlongRay = tLocal * safeScale,
                    worldHitPoint = worldHit
                )
            }
            return null
        }

        // Concave cylinder centered at (0, y, R) with radius R.
        val theta = c * MAX_CURVE_SWEEP_RAD
        val radius = widthMeters / theta
        val ocX = localOrigin.x
        val ocZ = localOrigin.z - radius

        val a = localDir.x * localDir.x + localDir.z * localDir.z
        if (a < 1e-6f) return null
        val b = 2f * (ocX * localDir.x + ocZ * localDir.z)
        val q = ocX * ocX + ocZ * ocZ - radius * radius
        val discriminant = b * b - 4f * a * q
        if (discriminant < 0f) return null

        val sqrtD = sqrt(discriminant)
        val t1 = (-b - sqrtD) / (2f * a)
        val t2 = (-b + sqrtD) / (2f * a)

        // Check both intersections (front concave inner wall is usually the farther positive t
        // when ray starts near center, or nearer positive t depending on camera position).
        val candidates = listOf(t1, t2).filter { it > 0f }.sorted()
        for (tLocal in candidates) {
            val hitLocal = localOrigin + (localDir * tLocal)
            // Compute angle around cylinder center (0, y, R): vector from center to hit is (x, z - R)
            // At u=0.5, hit=(0, y, 0) -> (0, -R), so alpha = atan2(x, R - z)
            val alpha = atan2(hitLocal.x, radius - hitLocal.z)
            val halfTheta = theta * 0.5f
            if (alpha < -halfTheta || alpha > halfTheta) continue

            val u = (alpha / theta) + 0.5f
            if (hitLocal.y in -halfH..halfH) {
                val v = 0.5f - (hitLocal.y / heightMeters)
                val worldHit = pose.position + rotateVector(pose.rotation, hitLocal * safeScale)
                return ScreenHitResult(
                    windowId = windowId,
                    region = HitRegion.VIEWPORT,
                    u = u.coerceIn(0f, 1f),
                    v = v.coerceIn(0f, 1f),
                    distanceAlongRay = tLocal * safeScale,
                    worldHitPoint = worldHit
                )
            }
            if (hitLocal.y in halfH..bezelTop) {
                val worldHit = pose.position + rotateVector(pose.rotation, hitLocal * safeScale)
                return ScreenHitResult(
                    windowId = windowId,
                    region = HitRegion.TITLE_BEZEL,
                    u = u.coerceIn(0f, 1f),
                    v = 0f,
                    distanceAlongRay = tLocal * safeScale,
                    worldHitPoint = worldHit
                )
            }
        }
        return null
    }

    /**
     * Solves magnetic Wall-Snap (flush against vertical wall) or Desk-Stand (tilted 15 deg above desk).
     */
    fun computeSnapPose(
        currentPose: SpatialPose,
        cameraPos: Vec3,
        planes: List<DetectedPlaneCandidate>,
        wallSnapThresholdMeters: Float = 0.55f,
        deskSnapThresholdMeters: Float = 0.65f
    ): SnapOutcome {
        var bestWall: Pair<DetectedPlaneCandidate, Float>? = null
        var bestDesk: Pair<DetectedPlaneCandidate, Float>? = null

        for (plane in planes) {
            val dist = length(currentPose.position - plane.center)
            if (plane.isVertical) {
                if (dist <= wallSnapThresholdMeters && (bestWall == null || dist < bestWall.second)) {
                    bestWall = plane to dist
                }
            } else if (plane.normal.y > 0.7f) {
                if (dist <= deskSnapThresholdMeters && (bestDesk == null || dist < bestDesk.second)) {
                    bestDesk = plane to dist
                }
            }
        }

        if (bestWall != null) {
            val wall = bestWall.first
            val toCam = cameraPos - wall.center
            val n = if (dot(wall.normal, toCam) >= 0f) wall.normal else wall.normal * -1f
            val horizNormal = normalize(Vec3(n.x, 0f, n.z))
            val snappedPos = wall.center + (horizNormal * 0.03f)
            val snappedRot = lookRotation(horizNormal)
            return SnapOutcome(
                pose = SpatialPose(snappedPos, snappedRot),
                snappedToWall = true,
                snappedToDesk = false,
                targetLabel = "Wall ${wall.id}"
            )
        }

        if (bestDesk != null) {
            val desk = bestDesk.first
            val toCamHoriz = normalize(Vec3(cameraPos.x - desk.center.x, 0f, cameraPos.z - desk.center.z))
            val tiltedForward = normalize(Vec3(toCamHoriz.x, 0.26f, toCamHoriz.z))
            val snappedPos = Vec3(currentPose.position.x, desk.center.y + 0.42f, currentPose.position.z)
            return SnapOutcome(
                pose = SpatialPose(snappedPos, lookRotation(tiltedForward)),
                snappedToWall = false,
                snappedToDesk = true,
                targetLabel = "Desk ${desk.id}"
            )
        }

        // Fallback: snap upright in front of camera at current distance
        val dir = normalize(Vec3(currentPose.position.x - cameraPos.x, 0f, currentPose.position.z - cameraPos.z))
        val facingCam = normalize(Vec3(-dir.x, 0f, -dir.z))
        return SnapOutcome(
            pose = SpatialPose(currentPose.position, lookRotation(facingCam)),
            snappedToWall = false,
            snappedToDesk = false,
            targetLabel = "Aligned Upright"
        )
    }

    /**
     * Smooth Follow-Gaze HUD target pose computed from camera position & forward vector.
     */
    fun computeFollowGazePose(
        currentPose: SpatialPose,
        cameraPosition: Vec3,
        cameraForward: Vec3,
        distanceMeters: Float,
        smoothingAlpha: Float = 0.12f
    ): SpatialPose {
        val fwd = normalize(cameraForward)
        val targetPos = cameraPosition + (fwd * distanceMeters.coerceIn(0.6f, 4.0f))
        val faceUser = normalize(Vec3(-fwd.x, -fwd.y * 0.35f, -fwd.z))
        val targetRot = lookRotation(faceUser)
        return SpatialPose(
            position = lerp(currentPose.position, targetPos, smoothingAlpha),
            rotation = slerp(currentPose.rotation, targetRot, smoothingAlpha)
        )
    }

    private fun matrixToQuaternion(
        m00: Float, m01: Float, m02: Float,
        m10: Float, m11: Float, m12: Float,
        m20: Float, m21: Float, m22: Float
    ): Quat {
        val trace = m00 + m11 + m22
        return if (trace > 0f) {
            val s = 0.5f / sqrt(trace + 1f)
            normalizeQuat(
                Quat(
                    w = 0.25f / s,
                    x = (m21 - m12) * s,
                    y = (m02 - m20) * s,
                    z = (m10 - m01) * s
                )
            )
        } else if (m00 > m11 && m00 > m22) {
            val s = 2f * sqrt(1f + m00 - m11 - m22)
            normalizeQuat(
                Quat(
                    w = (m21 - m12) / s,
                    x = 0.25f * s,
                    y = (m01 + m10) / s,
                    z = (m02 + m20) / s
                )
            )
        } else if (m11 > m22) {
            val s = 2f * sqrt(1f + m11 - m00 - m22)
            normalizeQuat(
                Quat(
                    w = (m02 - m20) / s,
                    x = (m01 + m10) / s,
                    y = 0.25f * s,
                    z = (m12 + m21) / s
                )
            )
        } else {
            val s = 2f * sqrt(1f + m22 - m00 - m11)
            normalizeQuat(
                Quat(
                    w = (m10 - m01) / s,
                    x = (m02 + m20) / s,
                    y = (m12 + m21) / s,
                    z = 0.25f * s
                )
            )
        }
    }
}
