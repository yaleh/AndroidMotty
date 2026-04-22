package com.example.androidmotty.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Phase10ReviewTest {
    @Test
    fun `phase 10 review points to one dated current evidence set and no ambiguous root aliases`() {
        val repoRoot = locateRepoRoot()
        val artifactsDir = repoRoot.resolve(".codex-artifacts")
        val reviewDoc = repoRoot.resolve("docs/phase-10-review.md")

        val requiredArtifacts = listOf(
            "2026-04-22-preview-monitor-runtime-current.png",
            "2026-04-22-preview-tunnel-prototype-current.png",
            "2026-04-22-preview-flash-prototype-current.png",
            "2026-04-22-preview-settings-current.png",
            "2026-04-22-device-monitor-runtime-current.png",
            "2026-04-22-device-tunnel-prototype-current.png",
            "2026-04-22-device-flash-prototype-current.png",
            "2026-04-22-device-settings-current.png"
        )

        val rootArtifactNames = artifactsDir.listFiles()
            ?.filter(File::isFile)
            ?.map(File::getName)
            .orEmpty()

        requiredArtifacts.forEach { filename ->
            assertTrue("Expected current evidence artifact $filename in .codex-artifacts root", filename in rootArtifactNames)
        }

        val forbiddenAliasPattern = Regex(
            pattern = """(?i).*(latest|final|phase\d+|stage\d+|current-review).*\.(png|jpe?g|webp)$"""
        )
        val remainingAmbiguousArtifacts = rootArtifactNames.filter { name ->
            forbiddenAliasPattern.matches(name)
        }
        assertTrue(
            "Expected ambiguous screenshot aliases to be archived out of .codex-artifacts root, but found $remainingAmbiguousArtifacts",
            remainingAmbiguousArtifacts.isEmpty()
        )

        val reviewText = reviewDoc.readText()
        requiredArtifacts.forEach { filename ->
            assertTrue("Expected review doc to cite $filename", reviewText.contains(filename))
        }
        assertFalse(reviewText.contains("latest.png"))
        assertFalse(reviewText.contains("final.png"))
    }

    private fun locateRepoRoot(): File {
        var current: File? = File(System.getProperty("user.dir"))
        repeat(5) {
            if (current?.resolve("settings.gradle.kts")?.exists() == true) {
                return current!!
            }
            current = current?.parentFile
        }
        error("Unable to locate repository root from ${System.getProperty("user.dir")}")
    }
}
