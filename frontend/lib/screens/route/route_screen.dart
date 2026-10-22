
import 'package:flutter/material.dart';

import '../../theme/app_colors.dart';
import '../../widgets/glass_background.dart';
import '../../widgets/glass_card.dart';

class RouteScreen extends StatefulWidget {
  const RouteScreen({super.key});

  @override
  State<RouteScreen> createState() => _RouteScreenState();
}

class _RouteScreenState extends State<RouteScreen> {
  int selectedDay = 0;

  final List<String> days = [
    'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun',
  ];

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      body: GlassBackground(
        child: SingleChildScrollView(
          physics: const AlwaysScrollableScrollPhysics(),
          padding: const EdgeInsets.fromLTRB(20, 24, 20, 130),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const Text(
                'Route & Schedule',
                style: TextStyle(
                  fontSize: 27,
                  fontWeight: FontWeight.w700,
                  color: AppColors.textPrimary,
                ),
              ),
              const SizedBox(height: 6),
              const Text(
                'Your pickup route and daily schedule',
                style: TextStyle(
                  fontSize: 14,
                  color: AppColors.textSecondary,
                ),
              ),
              const SizedBox(height: 24),


              // Weekly schedule selector
              const Text(
                'Weekly Schedule',
                style: TextStyle(
                  fontSize: 19,
                  fontWeight: FontWeight.w700,
                  color: AppColors.textPrimary,
                ),
              ),
              const SizedBox(height: 12),

              GlassCard(
                padding: const EdgeInsets.all(12),
                child: Row(
                  children: List.generate(days.length, (index) {
                    final bool isSelected = selectedDay == index;

                    return Expanded(
                      child: Padding(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 2,
                        ),
                        child: GestureDetector(
                          onTap: () {
                            setState(() {
                              selectedDay = index;
                            });
                          },
                          child: AnimatedContainer(
                            duration: const Duration(milliseconds: 180),
                            padding: const EdgeInsets.symmetric(
                              vertical: 12,
                            ),
                            decoration: BoxDecoration(
                              gradient: isSelected
                                  ? const LinearGradient(
                                colors: [
                                  AppColors.primary,
                                  AppColors.accent,
                                ],
                              )
                                  : null,
                              color: isSelected
                                  ? null
                                  : AppColors.glassLight,
                              borderRadius: BorderRadius.circular(12),
                            ),
                            child: Center(
                              child: Text(
                                days[index],
                                style: TextStyle(
                                  fontSize: 11,
                                  fontWeight: FontWeight.w700,
                                  color: isSelected
                                      ? Colors.white
                                      : AppColors.textPrimary,
                                ),
                              ),
                            ),
                          ),
                        ),
                      ),
                    );
                  }),
                ),
              ),

              const SizedBox(height: 20),

              // Route summary
              GlassCard(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      children: [
                        Container(
                          width: 48,
                          height: 48,
                          decoration: BoxDecoration(
                            gradient: const LinearGradient(
                              colors: [
                                AppColors.primary,
                                AppColors.accent,
                              ],
                            ),
                            borderRadius: BorderRadius.circular(15),
                          ),
                          child: const Icon(
                            Icons.route_rounded,
                            color: Colors.white,
                            size: 26,
                          ),
                        ),
                        const SizedBox(width: 14),
                        const Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                'Route VT101',
                                style: TextStyle(
                                  fontSize: 19,
                                  fontWeight: FontWeight.w700,
                                  color: AppColors.textPrimary,
                                ),
                              ),
                              SizedBox(height: 4),
                              Text(
                                'Employee pickup route',
                                style: TextStyle(
                                  fontSize: 12,
                                  color: AppColors.textSecondary,
                                ),
                              ),
                            ],
                          ),
                        ),
                        const Icon(
                          Icons.verified_rounded,
                          color: AppColors.success,
                        ),
                      ],
                    ),
                    const SizedBox(height: 22),
                    const Row(
                      children: [
                        Expanded(
                          child: _RouteStat(
                            label: 'Pickup',
                            value: '06:00 AM',
                            icon: Icons.access_time_rounded,
                          ),
                        ),
                        SizedBox(width: 12),
                        Expanded(
                          child: _RouteStat(
                            label: 'Destination',
                            value: '07:00 AM',
                            icon: Icons.business_rounded,
                          ),
                        ),
                      ],
                    ),
                  ],
                ),
              ),

              const SizedBox(height: 24),

              const Text(
                'Your Route',
                style: TextStyle(
                  fontSize: 19,
                  fontWeight: FontWeight.w700,
                  color: AppColors.textPrimary,
                ),
              ),
              const SizedBox(height: 12),

              // Route timeline
              GlassCard(
                child: Column(
                  children: const [
                    _RouteStop(
                      number: '1',
                      title: 'Rahul Sharma',
                      subtitle: 'Sector 21',
                      time: '05:45 AM',
                      completed: true,
                    ),
                    _RouteStop(
                      number: '2',
                      title: 'Your Pickup',
                      subtitle: 'Sector 24',
                      time: '06:00 AM',
                      current: true,
                    ),
                    _RouteStop(
                      number: '3',
                      title: 'Priya Singh',
                      subtitle: 'Sector 18',
                      time: '06:15 AM',
                    ),
                    _RouteStop(
                      number: '4',
                      title: 'Corporate Office',
                      subtitle: 'Final destination',
                      time: '07:00 AM',
                      destination: true,
                      isLast: true,
                    ),
                  ],
                ),
              ),

              const SizedBox(height: 24),

              const Text(
                'Daily Schedule',
                style: TextStyle(
                  fontSize: 19,
                  fontWeight: FontWeight.w700,
                  color: AppColors.textPrimary,
                ),
              ),
              const SizedBox(height: 12),

              GlassCard(
                child: Column(
                  children: [
                    if (selectedDay == 5 || selectedDay == 6) ...[
                      Icon(
                        Icons.weekend_rounded,
                        size: 38,
                        color: AppColors.accent,
                      ),
                      const SizedBox(height: 10),
                      Text(
                        selectedDay == 5 ? 'Saturday Schedule' : 'Sunday Schedule',
                        style: const TextStyle(
                          fontSize: 16,
                          fontWeight: FontWeight.w700,
                          color: AppColors.textPrimary,
                        ),
                      ),
                      const SizedBox(height: 6),
                      const Text(
                        'No regular office trips scheduled.',
                        textAlign: TextAlign.center,
                        style: TextStyle(
                          fontSize: 13,
                          color: AppColors.textSecondary,
                        ),
                      ),
                    ] else ...[
                      const _ScheduleRow(
                        icon: Icons.wb_twilight_rounded,
                        title: 'Morning Pickup',
                        time: '06:00 AM',
                        subtitle: 'Home to office',
                      ),
                      const Divider(
                        color: AppColors.glassBorder,
                        height: 28,
                      ),
                      const _ScheduleRow(
                        icon: Icons.nights_stay_rounded,
                        title: 'Evening Drop',
                        time: '06:00 PM',
                        subtitle: 'Office to home',
                      ),
                    ],
                  ],
                ),
              ),

              const SizedBox(height: 18),

              const Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Icon(
                    Icons.info_outline_rounded,
                    color: AppColors.primary,
                    size: 20,
                  ),
                  SizedBox(width: 10),
                  Expanded(
                    child: Text(
                      'Times and stops are sample data for the frontend preview.',
                      style: TextStyle(
                        fontSize: 12,
                        color: AppColors.textSecondary,
                      ),
                    ),
                  ),
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _RouteStat extends StatelessWidget {
  final String label;
  final String value;
  final IconData icon;

  const _RouteStat({
    required this.label,
    required this.value,
    required this.icon,
  });

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: AppColors.glassLight,
        borderRadius: BorderRadius.circular(15),
        border: Border.all(color: AppColors.glassBorder),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Icon(icon, size: 20, color: AppColors.primary),
          const SizedBox(height: 10),
          Text(
            label,
            style: const TextStyle(
              fontSize: 11,
              color: AppColors.textSecondary,
            ),
          ),
          const SizedBox(height: 4),
          Text(
            value,
            style: const TextStyle(
              fontSize: 14,
              fontWeight: FontWeight.w700,
              color: AppColors.textPrimary,
            ),
          ),
        ],
      ),
    );
  }
}

class _RouteStop extends StatelessWidget {
  final String number;
  final String title;
  final String subtitle;
  final String time;
  final bool completed;
  final bool current;
  final bool destination;
  final bool isLast;

  const _RouteStop({
    required this.number,
    required this.title,
    required this.subtitle,
    required this.time,
    this.completed = false,
    this.current = false,
    this.destination = false,
    this.isLast = false,
  });

  @override
  Widget build(BuildContext context) {
    final Color stopColor = completed
        ? AppColors.success
        : current
        ? AppColors.primary
        : destination
        ? AppColors.accent
        : AppColors.textSecondary;

    return IntrinsicHeight(
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          SizedBox(
            width: 36,
            child: Column(
              children: [
                Container(
                  width: 32,
                  height: 32,
                  decoration: BoxDecoration(
                    shape: BoxShape.circle,
                    color: stopColor.withValues(alpha: 0.13),
                    border: Border.all(
                      color: stopColor.withValues(alpha: 0.5),
                    ),
                  ),
                  child: Center(
                    child: Icon(
                      completed
                          ? Icons.check_rounded
                          : destination
                          ? Icons.business_rounded
                          : Icons.location_on_rounded,
                      color: stopColor,
                      size: 17,
                    ),
                  ),
                ),
                if (!isLast)
                  Expanded(
                    child: Container(
                      width: 2,
                      constraints: const BoxConstraints(
                        minHeight: 38,
                      ),
                      color: AppColors.glassBorder,
                    ),
                  ),
              ],
            ),
          ),
          const SizedBox(width: 12),
          Expanded(
            child: Padding(
              padding: const EdgeInsets.only(bottom: 22, top: 2),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    title,
                    style: TextStyle(
                      fontSize: 14,
                      fontWeight: FontWeight.w700,
                      color: AppColors.textPrimary,
                    ),
                  ),
                  const SizedBox(height: 4),
                  Text(
                    subtitle,
                    style: const TextStyle(
                      fontSize: 12,
                      color: AppColors.textSecondary,
                    ),
                  ),
                  if (current) ...[
                    const SizedBox(height: 7),
                    const Text(
                      'Your assigned pickup point',
                      style: TextStyle(
                        fontSize: 11,
                        fontWeight: FontWeight.w600,
                        color: AppColors.primary,
                      ),
                    ),
                  ],
                ],
              ),
            ),
          ),
          const SizedBox(width: 4),
          Text(
            time,
            style: const TextStyle(
              fontSize: 11,
              fontWeight: FontWeight.w600,
              color: AppColors.textPrimary,
            ),
          ),
        ],
      ),
    );
  }
}

class _ScheduleRow extends StatelessWidget {
  final IconData icon;
  final String title;
  final String time;
  final String subtitle;

  const _ScheduleRow({
    required this.icon,
    required this.title,
    required this.time,
    required this.subtitle,
  });

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        Container(
          width: 44,
          height: 44,
          decoration: BoxDecoration(
            color: AppColors.primary.withValues(alpha: 0.10),
            borderRadius: BorderRadius.circular(13),
          ),
          child: Icon(icon, color: AppColors.primary),
        ),
        const SizedBox(width: 12),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                title,
                style: const TextStyle(
                  fontSize: 14,
                  fontWeight: FontWeight.w700,
                  color: AppColors.textPrimary,
                ),
              ),
              const SizedBox(height: 4),
              Text(
                subtitle,
                style: const TextStyle(
                  fontSize: 12,
                  color: AppColors.textSecondary,
                ),
              ),
            ],
          ),
        ),
        Text(
          time,
          style: const TextStyle(
            fontSize: 12,
            fontWeight: FontWeight.w700,
            color: AppColors.textPrimary,
          ),
        ),
      ],
    );
  }
}
