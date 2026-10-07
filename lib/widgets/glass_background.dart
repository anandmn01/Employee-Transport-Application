import 'dart:ui';

import 'package:flutter/material.dart';

import '../theme/app_colors.dart';

class GlassBackground extends StatelessWidget {
  final Widget child;

  const GlassBackground({
    super.key,
    required this.child,
  });

  @override
  Widget build(BuildContext context) {
    return Container(
      decoration: const BoxDecoration(
        gradient: LinearGradient(
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
          colors: [
            AppColors.backgroundTop,
            AppColors.backgroundBottom,
          ],
        ),
      ),
      child: Stack(
        children: [
          // Blue glow
          Positioned(
            top: -100,
            left: -80,
            child: _GlowCircle(
              size: 260,
              color: AppColors.primary.withValues(alpha: 0.18),
            ),
          ),

          // Purple glow
          Positioned(
            top: 180,
            right: -100,
            child: _GlowCircle(
              size: 280,
              color: AppColors.accent.withValues(alpha: 0.16),
            ),
          ),

          // Bottom blue glow
          Positioned(
            bottom: -120,
            left: 60,
            child: _GlowCircle(
              size: 260,
              color: AppColors.primary.withValues(alpha: 0.12),
            ),
          ),

          // Blur layer
          Positioned.fill(
            child: BackdropFilter(
              filter: ImageFilter.blur(
                sigmaX: 50,
                sigmaY: 50,
              ),
              child: Container(
                color: Colors.transparent,
              ),
            ),
          ),

          // Screen content
          SafeArea(
            child: child,
          ),
        ],
      ),
    );
  }
}

class _GlowCircle extends StatelessWidget {
  final double size;
  final Color color;

  const _GlowCircle({
    required this.size,
    required this.color,
  });

  @override
  Widget build(BuildContext context) {
    return Container(
      width: size,
      height: size,
      decoration: BoxDecoration(
        shape: BoxShape.circle,
        color: color,
      ),
    );
  }
}