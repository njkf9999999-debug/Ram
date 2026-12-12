package com.example.util

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Deterministic visual QR-style matrix generated from a profile URL/username
 * with authentic finder patterns and deterministic data modules.
 */
@Composable
fun ProfileQrMatrix(
    payload: String,
    modifier: Modifier = Modifier,
    foregroundColor: Color = Color(0xFF0F172A),
    backgroundColor: Color = Color.White
) {
    val grid = remember(payload) { buildMatrix(payload, 21) }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(backgroundColor)
            .padding(14.dp)
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val n = grid.size
            val cellW = size.width / n
            val cellH = size.height / n
            for (r in 0 until n) {
                for (c in 0 until n) {
                    if (grid[r][c]) {
                        drawRect(
                            color = foregroundColor,
                            topLeft = Offset(c * cellW, r * cellH),
                            size = Size(cellW + 0.5f, cellH + 0.5f)
                        )
                    }
                }
            }
        }
    }
}

private fun buildMatrix(payload: String, size: Int): Array<BooleanArray> {
    val matrix = Array(size) { BooleanArray(size) }
    val reserved = Array(size) { BooleanArray(size) }

    fun placeFinder(startR: Int, startC: Int) {
        for (r in -1..7) {
            for (c in -1..7) {
                val rr = startR + r
                val cc = startC + c
                if (rr in 0 until size && cc in 0 until size) {
                    reserved[rr][cc] = true
                    val inBox = r in 0..6 && c in 0..6
                    val dark = inBox && (
                        r == 0 || r == 6 || c == 0 || c == 6 ||
                            (r in 2..4 && c in 2..4)
                        )
                    matrix[rr][cc] = dark
                }
            }
        }
    }

    placeFinder(0, 0)
    placeFinder(0, size - 7)
    placeFinder(size - 7, 0)

    for (i in 8 until size - 8) {
        reserved[6][i] = true
        reserved[i][6] = true
        matrix[6][i] = i % 2 == 0
        matrix[i][6] = i % 2 == 0
    }

    var seed = payload.hashCode().toLong() and 0xFFFFFFFFL
    if (seed == 0L) seed = 0x9E3779B9L
    for (r in 0 until size) {
        for (c in 0 until size) {
            if (!reserved[r][c]) {
                seed = (seed * 6364136223846793005L + 1442695040888963407L)
                val bit = ((seed ushr 32) and 1L) == 1L
                matrix[r][c] = bit
            }
        }
    }
    return matrix
}
