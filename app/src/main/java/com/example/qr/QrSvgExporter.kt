package com.example.qr

import android.util.Base64
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/**
 * Generates pure, editable SVG vector documents directly from ZXing's ByteMatrix.
 * Organized into clean semantic <g> layers suitable for Affinity Suite, Adobe Illustrator, and Inkscape.
 */
object QrSvgExporter {

    fun generateSvg(
        payload: String,
        config: QrStyleConfig,
        logo: QrLogoSource
    ): String? {
        val hasLogo = logo !is QrLogoSource.None
        val encoded = QrCustomRenderer.encode(payload, config, hasLogo) ?: return null
        val n = encoded.moduleCount
        val quiet = config.safeQuietZone
        val framePad = if (config.showOuterFrame) 1.6f else 0f
        val captionHeight = if (config.caption.isNotBlank()) (n + quiet * 2f) * 0.12f else 0f

        val viewWidth = n + quiet * 2f + framePad * 2f
        val viewHeight = viewWidth + captionHeight
        val originX = framePad + quiet
        val originY = framePad + quiet

        val fgHex = toHex(config.foregroundArgb)
        val fg2Hex = toHex(config.secondaryForegroundArgb)
        val bgHex = toHex(config.backgroundArgb)
        val finderFrameHex = if (config.customFinderColorEnabled) toHex(config.finderFrameArgb) else fgHex
        val finderPupilHex = if (config.customFinderColorEnabled) toHex(config.finderPupilArgb) else fgHex
        val dataFill = when (config.gradientMode) {
            QrGradientMode.SOLID -> fgHex
            QrGradientMode.LINEAR -> "url(#qr-linear-grad)"
            QrGradientMode.RADIAL -> "url(#qr-radial-grad)"
        }

        val sb = StringBuilder(8192)
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine(
            """<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" width="${config.sizePx}" height="${(config.sizePx * (viewHeight / viewWidth)).toInt()}" viewBox="0 0 ${fmt(viewWidth)} ${fmt(viewHeight)}">"""
        )

        // <defs>: gradients
        if (config.gradientMode != QrGradientMode.SOLID) {
            sb.appendLine("  <defs>")
            if (config.gradientMode == QrGradientMode.LINEAR) {
                val rad = Math.toRadians(config.gradientAngleDeg.toDouble())
                val x1 = 50 - cos(rad) * 50
                val y1 = 50 - sin(rad) * 50
                val x2 = 50 + cos(rad) * 50
                val y2 = 50 + sin(rad) * 50
                sb.appendLine(
                    """    <linearGradient id="qr-linear-grad" x1="${fmt(x1)}%" y1="${fmt(y1)}%" x2="${fmt(x2)}%" y2="${fmt(y2)}%">"""
                )
                sb.appendLine("""      <stop offset="0%" stop-color="$fgHex"/>""")
                sb.appendLine("""      <stop offset="100%" stop-color="$fg2Hex"/>""")
                sb.appendLine("    </linearGradient>")
            } else {
                sb.appendLine("""    <radialGradient id="qr-radial-grad" cx="50%" cy="50%" r="65%">""")
                sb.appendLine("""      <stop offset="0%" stop-color="$fgHex"/>""")
                sb.appendLine("""      <stop offset="100%" stop-color="$fg2Hex"/>""")
                sb.appendLine("    </radialGradient>")
            }
            sb.appendLine("  </defs>")
        }

        // Background layer
        if (!config.transparentBackground) {
            sb.appendLine("""  <g id="qr-background">""")
            sb.appendLine(
                """    <rect x="0" y="0" width="${fmt(viewWidth)}" height="${fmt(viewHeight)}" fill="$bgHex"/>"""
            )
            sb.appendLine("  </g>")
        }

        // Optional outer border frame
        if (config.showOuterFrame) {
            val stroke = 0.55f
            val rx = viewWidth * 0.055f
            sb.appendLine("""  <g id="qr-frame">""")
            sb.appendLine(
                """    <rect x="${fmt(stroke)}" y="${fmt(stroke)}" width="${fmt(viewWidth - stroke * 2f)}" height="${fmt(viewHeight - stroke * 2f)}" rx="${fmt(rx)}" ry="${fmt(rx)}" fill="none" stroke="${toHex(config.outerFrameColorArgb)}" stroke-width="${fmt(stroke)}"/>"""
            )
            sb.appendLine("  </g>")
        }

        // Data modules merged into a single clean compound <path>
        val modulePathData = StringBuilder(4096)
        val matrix = encoded.matrix
        for (y in 0 until n) {
            for (x in 0 until n) {
                if (matrix[x, y].toInt() != 1) continue
                if (QrCustomRenderer.isInFinderZone(x, y, n)) continue
                if (QrCustomRenderer.isInsideLogoExclusion(x, y, n, config, hasLogo)) continue

                val px = originX + x
                val py = originY + y
                val isTiming = QrCustomRenderer.isInTimingZone(x, y, n)
                val isAlignment = QrCustomRenderer.isInAlignmentZone(x, y, n, encoded.alignmentCenters)

                val effectiveShape = when {
                    isTiming && config.timingAsDots -> QrModuleShape.CIRCLE
                    isAlignment && !config.alignmentFollowsModule -> QrModuleShape.SQUARE
                    else -> config.moduleShape
                }

                val connectLeft = x > 0 && matrix[x - 1, y].toInt() == 1 && !QrCustomRenderer.isInFinderZone(x - 1, y, n)
                val connectRight = x < n - 1 && matrix[x + 1, y].toInt() == 1 && !QrCustomRenderer.isInFinderZone(x + 1, y, n)
                val connectUp = y > 0 && matrix[x, y - 1].toInt() == 1 && !QrCustomRenderer.isInFinderZone(x, y - 1, n)
                val connectDown = y < n - 1 && matrix[x, y + 1].toInt() == 1 && !QrCustomRenderer.isInFinderZone(x, y + 1, n)

                appendSvgModule(modulePathData, effectiveShape, px, py, connectLeft, connectRight, connectUp, connectDown)
            }
        }
        sb.appendLine("""  <g id="qr-data-modules" fill="$dataFill">""")
        sb.appendLine("""    <path d="${modulePathData.toString().trim()}"/>""")
        sb.appendLine("  </g>")

        // Finders layer (frame + pupil grouped cleanly for easy recoloring)
        val frameFill = if (config.customFinderColorEnabled) finderFrameHex else dataFill
        val pupilFill = if (config.customFinderColorEnabled) finderPupilHex else dataFill
        sb.appendLine("""  <g id="qr-finders">""")
        val finderOrigins = listOf(0 to 0, (n - 7) to 0, 0 to (n - 7))
        for ((fx, fy) in finderOrigins) {
            val left = originX + fx
            val top = originY + fy
            val ringD = buildString {
                appendFinderOuterSvgPath(this, left, top, 7f, config.finderFrameShape)
                append(" ")
                appendFinderOuterSvgPath(this, left + 1f, top + 1f, 5f, config.finderFrameShape)
            }
            val pupilD = buildPupilSvgPath(left + 2f, top + 2f, 3f, config.finderPupilShape)
            sb.appendLine("""    <path fill-rule="evenodd" fill="$frameFill" d="$ringD"/>""")
            sb.appendLine("""    <path fill="$pupilFill" d="$pupilD"/>""")
        }
        sb.appendLine("  </g>")

        // Center Logo layer
        if (hasLogo) {
            val logoSize = n * config.logoSizeRatio.coerceIn(0.12f, 0.22f)
            val pad = logoSize * config.logoPaddingRatio.coerceIn(0.08f, 0.28f)
            val cx = originX + n / 2f
            val cy = originY + n / 2f
            val maskBg = if (config.transparentBackground) "#FFFFFF" else bgHex
            val boxLeft = cx - logoSize / 2f - pad
            val boxTop = cy - logoSize / 2f - pad
            val boxSize = logoSize + pad * 2f

            sb.appendLine("""  <g id="qr-logo">""")
            when (config.logoMaskShape) {
                QrLogoMaskShape.CIRCLE -> {
                    sb.appendLine("""    <circle cx="${fmt(cx)}" cy="${fmt(cy)}" r="${fmt(boxSize / 2f)}" fill="$maskBg"/>""")
                }
                QrLogoMaskShape.ROUNDED_SQUARE -> {
                    val corner = boxSize * 0.22f
                    sb.appendLine("""    <rect x="${fmt(boxLeft)}" y="${fmt(boxTop)}" width="${fmt(boxSize)}" height="${fmt(boxSize)}" rx="${fmt(corner)}" ry="${fmt(corner)}" fill="$maskBg"/>""")
                }
                QrLogoMaskShape.NONE -> Unit
            }

            val logoLeft = cx - logoSize / 2f
            val logoTop = cy - logoSize / 2f
            when (logo) {
                is QrLogoSource.None -> Unit
                is QrLogoSource.BuiltIn -> {
                    val scale = logoSize / 24f
                    sb.appendLine("""    <g transform="translate(${fmt(logoLeft)}, ${fmt(logoTop)}) scale(${fmt(scale)})">""")
                    sb.appendLine("""      <path fill="${toHex(logo.tintArgb)}" d="${logo.icon.svgPathData}"/>""")
                    sb.appendLine("    </g>")
                }
                is QrLogoSource.UploadedSvg -> {
                    // Embed sanitized SVG directly as nested <svg> keeping full vector editability
                    val innerViewBox = extractViewBox(logo.rawSvg) ?: "0 0 100 100"
                    val innerBody = extractSvgInnerBody(logo.rawSvg)
                    sb.appendLine(
                        """    <svg x="${fmt(logoLeft)}" y="${fmt(logoTop)}" width="${fmt(logoSize)}" height="${fmt(logoSize)}" viewBox="$innerViewBox" preserveAspectRatio="xMidYMid meet">"""
                    )
                    sb.appendLine("      $innerBody")
                    sb.appendLine("    </svg>")
                }
                is QrLogoSource.UploadedRaster -> {
                    val b64 = Base64.encodeToString(logo.pngBytes, Base64.NO_WRAP)
                    sb.appendLine(
                        """    <image x="${fmt(logoLeft)}" y="${fmt(logoTop)}" width="${fmt(logoSize)}" height="${fmt(logoSize)}" preserveAspectRatio="xMidYMid meet" href="data:${logo.mimeType};base64,$b64"/>"""
                    )
                }
            }
            sb.appendLine("  </g>")
        }

        // Caption layer
        if (config.caption.isNotBlank()) {
            val captionHex = if (config.customFinderColorEnabled) finderFrameHex else fgHex
            val textY = viewWidth + captionHeight * 0.56f
            val fontSize = viewWidth * 0.048f
            val escapedCaption = escapeXml(config.caption.trim().take(36))
            sb.appendLine("""  <g id="qr-caption">""")
            sb.appendLine(
                """    <text x="${fmt(viewWidth / 2f)}" y="${fmt(textY)}" font-family="sans-serif" font-weight="700" font-size="${fmt(fontSize)}" fill="$captionHex" text-anchor="middle">$escapedCaption</text>"""
            )
            sb.appendLine("  </g>")
        }

        sb.appendLine("</svg>")
        return sb.toString()
    }

    private fun appendSvgModule(
        sb: StringBuilder,
        shape: QrModuleShape,
        x: Float,
        y: Float,
        connectLeft: Boolean,
        connectRight: Boolean,
        connectUp: Boolean,
        connectDown: Boolean
    ) {
        val gap = 0.06f
        val s = 1f - gap * 2f
        when (shape) {
            QrModuleShape.SQUARE -> {
                sb.append("M${fmt(x)} ${fmt(y)}h1v1h-1z ")
            }
            QrModuleShape.CIRCLE -> {
                val cx = x + 0.5f
                val cy = y + 0.5f
                val r = 0.44f
                sb.append("M${fmt(cx - r)} ${fmt(cy)}a${fmt(r)} ${fmt(r)} 0 1 0 ${fmt(r * 2)} 0a${fmt(r)} ${fmt(r)} 0 1 0 ${fmt(-r * 2)} 0z ")
            }
            QrModuleShape.ROUNDED -> {
                appendRoundedRectPath(sb, x + gap, y + gap, s, s, 0.28f)
            }
            QrModuleShape.HORIZONTAL_PILL -> {
                val lx = if (connectLeft) x else x + gap
                val rx = if (connectRight) x + 1f else x + 1f - gap
                val r = if (connectLeft && connectRight) 0f else 0.42f
                appendRoundedRectPath(sb, lx, y + gap, rx - lx, s, r)
            }
            QrModuleShape.VERTICAL_PILL -> {
                val ty = if (connectUp) y else y + gap
                val by = if (connectDown) y + 1f else y + 1f - gap
                val r = if (connectUp && connectDown) 0f else 0.42f
                appendRoundedRectPath(sb, x + gap, ty, s, by - ty, r)
            }
            QrModuleShape.DIAMOND -> {
                val cx = x + 0.5f
                val cy = y + 0.5f
                val h = 0.48f
                sb.append("M${fmt(cx)} ${fmt(cy - h)}L${fmt(cx + h)} ${fmt(cy)}L${fmt(cx)} ${fmt(cy + h)}L${fmt(cx - h)} ${fmt(cy)}z ")
            }
        }
    }

    private fun appendRoundedRectPath(sb: StringBuilder, x: Float, y: Float, w: Float, h: Float, rRaw: Float) {
        val r = rRaw.coerceAtMost(minOf(w, h) / 2f)
        if (r <= 0.01f) {
            sb.append("M${fmt(x)} ${fmt(y)}h${fmt(w)}v${fmt(h)}h${fmt(-w)}z ")
            return
        }
        sb.append(
            "M${fmt(x + r)} ${fmt(y)}" +
                "h${fmt(w - 2 * r)}" +
                "a${fmt(r)} ${fmt(r)} 0 0 1 ${fmt(r)} ${fmt(r)}" +
                "v${fmt(h - 2 * r)}" +
                "a${fmt(r)} ${fmt(r)} 0 0 1 ${fmt(-r)} ${fmt(r)}" +
                "h${fmt(-(w - 2 * r))}" +
                "a${fmt(r)} ${fmt(r)} 0 0 1 ${fmt(-r)} ${fmt(-r)}" +
                "v${fmt(-(h - 2 * r))}" +
                "a${fmt(r)} ${fmt(r)} 0 0 1 ${fmt(r)} ${fmt(-r)}z "
        )
    }

    private fun appendFinderOuterSvgPath(
        sb: StringBuilder,
        left: Float,
        top: Float,
        size: Float,
        shape: QrFinderFrameShape
    ) {
        when (shape) {
            QrFinderFrameShape.SQUARE -> {
                sb.append("M${fmt(left)} ${fmt(top)}h${fmt(size)}v${fmt(size)}h${fmt(-size)}z")
            }
            QrFinderFrameShape.CIRCLE -> {
                val r = size / 2f
                val cx = left + r
                val cy = top + r
                sb.append("M${fmt(cx - r)} ${fmt(cy)}a${fmt(r)} ${fmt(r)} 0 1 0 ${fmt(size)} 0a${fmt(r)} ${fmt(r)} 0 1 0 ${fmt(-size)} 0z")
            }
            QrFinderFrameShape.ROUNDED -> {
                appendRoundedRectPath(sb, left, top, size, size, size * 0.25f)
            }
            QrFinderFrameShape.LEAF -> {
                val r = size * 0.36f
                val s = size * 0.06f
                sb.append(
                    "M${fmt(left + r)} ${fmt(top)}" +
                        "L${fmt(left + size - s)} ${fmt(top)}" +
                        "Q${fmt(left + size)} ${fmt(top)} ${fmt(left + size)} ${fmt(top + s)}" +
                        "L${fmt(left + size)} ${fmt(top + size - r)}" +
                        "Q${fmt(left + size)} ${fmt(top + size)} ${fmt(left + size - r)} ${fmt(top + size)}" +
                        "L${fmt(left + s)} ${fmt(top + size)}" +
                        "Q${fmt(left)} ${fmt(top + size)} ${fmt(left)} ${fmt(top + size - s)}" +
                        "L${fmt(left)} ${fmt(top + r)}" +
                        "Q${fmt(left)} ${fmt(top)} ${fmt(left + r)} ${fmt(top)}z"
                )
            }
        }
    }

    private fun buildPupilSvgPath(left: Float, top: Float, size: Float, shape: QrFinderPupilShape): String {
        val sb = StringBuilder()
        when (shape) {
            QrFinderPupilShape.SQUARE -> sb.append("M${fmt(left)} ${fmt(top)}h${fmt(size)}v${fmt(size)}h${fmt(-size)}z")
            QrFinderPupilShape.CIRCLE -> {
                val r = size / 2f
                val cx = left + r
                val cy = top + r
                sb.append("M${fmt(cx - r)} ${fmt(cy)}a${fmt(r)} ${fmt(r)} 0 1 0 ${fmt(size)} 0a${fmt(r)} ${fmt(r)} 0 1 0 ${fmt(-size)} 0z")
            }
            QrFinderPupilShape.ROUNDED_DOT -> appendRoundedRectPath(sb, left, top, size, size, size * 0.30f)
        }
        return sb.toString().trim()
    }

    private fun extractViewBox(svg: String): String? {
        val vb = Regex("""viewBox\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
            .find(svg)?.groupValues?.getOrNull(1)
        if (!vb.isNullOrBlank()) return vb.trim()
        val w = Regex("""<svg[^>]*\bwidth\s*=\s*["']([0-9.]+)""", RegexOption.IGNORE_CASE)
            .find(svg)?.groupValues?.getOrNull(1)
        val h = Regex("""<svg[^>]*\bheight\s*=\s*["']([0-9.]+)""", RegexOption.IGNORE_CASE)
            .find(svg)?.groupValues?.getOrNull(1)
        return if (!w.isNullOrBlank() && !h.isNullOrBlank()) "0 0 $w $h" else null
    }

    private fun extractSvgInnerBody(svg: String): String {
        val start = svg.indexOf('>', startIndex = svg.indexOf("<svg", ignoreCase = true).coerceAtLeast(0))
        val end = svg.lastIndexOf("</svg>", ignoreCase = true)
        return if (start in 0 until end) svg.substring(start + 1, end).trim() else svg
    }

    private fun escapeXml(input: String): String =
        input
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    private fun toHex(argb: Int): String = String.format(Locale.US, "#%06X", argb and 0xFFFFFF)

    private fun fmt(v: Number): String = String.format(Locale.US, "%.2f", v.toDouble())
        .trimEnd('0')
        .trimEnd('.')
        .ifEmpty { "0" }
}
