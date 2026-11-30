package com.stayawake.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BaseMultiResolutionImage;
import java.awt.image.BufferedImage;

/**
 * Dynamically renders crisp multi-resolution system tray icons using Java 2D
 * Graphics so HiDPI / Retina displays remain sharp.
 */
public final class TrayIconRenderer {
	private static final Color ACTIVE_BG = new Color(0x10B981); // Emerald green
	private static final Color ACTIVE_FG = new Color(0xFFFFFF); // Crisp white
	private static final Color INACTIVE_BG = new Color(0x4B5563); // Muted slate gray
	private static final Color INACTIVE_FG = new Color(0xD1D5DB); // Soft gray

	private TrayIconRenderer() {
	}

	public static Image renderMultiResolution(boolean active) {
		int[] sizes = { 16, 20, 24, 32, 48, 64 };
		Image[] variants = new Image[sizes.length];
		for (int i = 0; i < sizes.length; i++) {
			variants[i] = render(active, sizes[i]);
		}
		return new BaseMultiResolutionImage(variants);
	}

	public static Image render(boolean active, int size) {
		int dim = Math.max(16, size);
		BufferedImage img = new BufferedImage(dim, dim, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		try {
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

			float pad = dim * 0.08f;
			float circleSize = dim - (pad * 2f);

			// Background badge
			g.setColor(active ? ACTIVE_BG : INACTIVE_BG);
			g.fill(new Ellipse2D.Float(pad, pad, circleSize, circleSize));

			// Stylized coffee cup / awake glyph
			g.setColor(active ? ACTIVE_FG : INACTIVE_FG);
			float cupW = dim * 0.42f;
			float cupH = dim * 0.36f;
			float cupX = dim * 0.24f;
			float cupY = dim * 0.42f;

			g.fill(new RoundRectangle2D.Float(cupX, cupY, cupW, cupH, dim * 0.12f, dim * 0.12f));

			// Cup handle
			g.setStroke(new BasicStroke(Math.max(1.4f, dim * 0.08f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.draw(new Arc2D.Float(cupX + cupW - dim * 0.04f, cupY + dim * 0.06f, dim * 0.18f, dim * 0.20f, -90, 180,
					Arc2D.OPEN));

			if (active) {
				// Rising steam lines when active
				g.setStroke(
						new BasicStroke(Math.max(1.2f, dim * 0.07f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
				float steamY1 = dim * 0.34f;
				float steamY2 = dim * 0.22f;
				int x1 = Math.round(cupX + cupW * 0.30f);
				int x2 = Math.round(cupX + cupW * 0.70f);
				g.drawLine(x1, Math.round(steamY1), x1, Math.round(steamY2));
				g.drawLine(x2, Math.round(steamY1), x2, Math.round(steamY2));
			} else {
				// Subtle diagonal slash when inactive
				g.setStroke(
						new BasicStroke(Math.max(1.4f, dim * 0.08f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
				g.drawLine(Math.round(dim * 0.24f), Math.round(dim * 0.24f), Math.round(dim * 0.76f),
						Math.round(dim * 0.76f));
			}
		} finally {
			g.dispose();
		}
		return img;
	}
}