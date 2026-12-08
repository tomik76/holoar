package com.holoar.spatial.spatial

import com.holoar.spatial.model.Quat
import com.holoar.spatial.model.SpatialPose
import com.holoar.spatial.model.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpatialMathTest {

    @Test
    fun `flat screen center ray hits UV (0_5, 0_5)`() {
        val pose = SpatialPose(
            position = Vec3(0f, 0f, -1.5f),
            rotation = Quat(0f, 0f, 0f, 1f)
        )
        val ray = SpatialMath.Ray(
            origin = Vec3(0f, 0f, 0f),
            direction = Vec3(0f, 0f, -1f)
        )

        val hit = SpatialMath.intersectScreen(
            windowId = "w1",
            ray = ray,
            pose = pose,
            scale = 1.0f,
            curvature = 0.0f
        )

        assertNotNull(hit)
        assertEquals(SpatialMath.HitRegion.VIEWPORT, hit!!.region)
        assertEquals(0.5f, hit.u, 1e-4f)
        assertEquals(0.5f, hit.v, 1e-4f)
        assertEquals(1.5f, hit.distanceAlongRay, 1e-4f)
    }

    @Test
    fun `flat screen top-left and bottom-right corners map to expected UV`() {
        val pose = SpatialPose(position = Vec3(0f, 0f, -2.0f))
        val halfW = SpatialMath.DEFAULT_SCREEN_WIDTH_METERS * 0.45f
        val halfH = SpatialMath.DEFAULT_SCREEN_HEIGHT_METERS * 0.45f

        val topLeftRay = SpatialMath.Ray(
            origin = Vec3(-halfW, halfH, 0f),
            direction = Vec3(0f, 0f, -1f)
        )
        val bottomRightRay = SpatialMath.Ray(
            origin = Vec3(halfW, -halfH, 0f),
            direction = Vec3(0f, 0f, -1f)
        )

        val tlHit = SpatialMath.intersectScreen("w1", topLeftRay, pose, 1.0f, 0.0f)
        val brHit = SpatialMath.intersectScreen("w1", bottomRightRay, pose, 1.0f, 0.0f)

        assertNotNull(tlHit)
        assertNotNull(brHit)
        assertTrue(tlHit!!.u < 0.1f && tlHit.v < 0.1f)
        assertTrue(brHit!!.u > 0.9f && brHit.v > 0.9f)
    }

    @Test
    fun `curved cylinder center and edge rays hit with monotonic UV`() {
        val pose = SpatialPose(position = Vec3(0f, 0f, -1.6f))
        val centerRay = SpatialMath.Ray(Vec3(0f, 0f, 0f), Vec3(0f, 0f, -1f))
        val leftRay = SpatialMath.Ray(Vec3(0f, 0f, 0f), SpatialMath.normalize(Vec3(-0.32f, 0f, -1f)))
        val rightRay = SpatialMath.Ray(Vec3(0f, 0f, 0f), SpatialMath.normalize(Vec3(0.32f, 0f, -1f)))

        val centerHit = SpatialMath.intersectScreen("w1", centerRay, pose, 1.0f, 0.8f)
        val leftHit = SpatialMath.intersectScreen("w1", leftRay, pose, 1.0f, 0.8f)
        val rightHit = SpatialMath.intersectScreen("w1", rightRay, pose, 1.0f, 0.8f)

        assertNotNull(centerHit)
        assertNotNull(leftHit)
        assertNotNull(rightHit)
        assertEquals(0.5f, centerHit!!.u, 1e-3f)
        assertEquals(0.5f, centerHit.v, 1e-3f)
        assertTrue(leftHit!!.u < centerHit.u)
        assertTrue(rightHit!!.u > centerHit.u)
    }

    @Test
    fun `ray hitting top bezel returns TITLE_BEZEL region`() {
        val pose = SpatialPose(position = Vec3(0f, 0f, -1.5f))
        val bezelY = (SpatialMath.DEFAULT_SCREEN_HEIGHT_METERS * 0.5f) + (SpatialMath.BEZEL_HEIGHT_METERS * 0.5f)
        val ray = SpatialMath.Ray(Vec3(0f, bezelY, 0f), Vec3(0f, 0f, -1f))

        val hit = SpatialMath.intersectScreen("w1", ray, pose, 1.0f, 0.4f)
        assertNotNull(hit)
        assertEquals(SpatialMath.HitRegion.TITLE_BEZEL, hit!!.region)
    }

    @Test
    fun `ray outside screen bounds returns null`() {
        val pose = SpatialPose(position = Vec3(0f, 0f, -1.5f))
        val ray = SpatialMath.Ray(Vec3(3.0f, 0f, 0f), Vec3(0f, 0f, -1f))
        val hit = SpatialMath.intersectScreen("w1", ray, pose, 1.0f, 0.5f)
        assertNull(hit)
    }

    @Test
    fun `magnetic wall snap aligns flush with nearby vertical plane`() {
        val wall = SpatialMath.DetectedPlaneCandidate(
            id = "V0",
            center = Vec3(0f, 1.2f, -2.0f),
            normal = Vec3(0f, 0f, 1f),
            isVertical = true,
            extentX = 2.5f,
            extentZ = 2.0f
        )
        val current = SpatialPose(position = Vec3(0.1f, 1.15f, -1.8f))
        val outcome = SpatialMath.computeSnapPose(
            currentPose = current,
            cameraPos = Vec3(0f, 1.2f, 0f),
            planes = listOf(wall)
        )

        assertTrue(outcome.snappedToWall)
        assertEquals(-1.97f, outcome.pose.position.z, 1e-3f)
    }

    @Test
    fun `levelUpright removes pitch and roll`() {
        val tilted = SpatialPose(
            position = Vec3(0f, 0f, -1.5f),
            rotation = SpatialMath.eulerDegreesToQuat(pitchDeg = 25f, yawDeg = 30f, rollDeg = 18f)
        )
        val leveled = SpatialMath.levelUpright(tilted)
        val up = SpatialMath.rotateVector(leveled.rotation, Vec3(0f, 1f, 0f))
        assertEquals(1f, up.y, 1e-3f)
    }
}
