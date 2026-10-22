import 'package:flutter/material.dart';

import '../../theme/app_colors.dart';
import '../../widgets/glass_background.dart';
import '../../widgets/glass_card.dart';

class TripHistoryScreen extends StatefulWidget {
  const TripHistoryScreen({super.key});

  @override
  State<TripHistoryScreen> createState() => _TripHistoryScreenState();
}

class _TripHistoryScreenState extends State<TripHistoryScreen> {
  String selectedFilter = 'All';

  final List<_TripRecord> trips = const [
    _TripRecord(
      date: '18 Oct 2026',
      time: '06:00 AM',
      title: 'Morning Pickup',
      destination: 'Corporate Office',
      route: 'VT101',
      cab: 'DL1ZD0254',
      status: 'Completed',
    ),
    _TripRecord(
      date: '17 Oct 2026',
      time: '06:00 PM',
      title: 'Evening Drop',
      destination: 'Sector 24',
      route: 'VT101',
      cab: 'DL1ZD0254',
      status: 'Completed',
    ),
    _TripRecord(
      date: '16 Oct 2026',
      time: '06:00 AM',
      title: 'Morning Pickup',
      destination: 'Corporate Office',
      route: 'VT101',
      cab: 'DL1ZD0254',
      status: 'Cancelled',
    ),
    _TripRecord(
      date: '15 Oct 2026',
      time: '06:00 PM',
      title: 'Evening Drop',
      destination: 'Sector 24',
      route: 'VT101',
      cab: 'DL1ZD0254',
      status: 'Completed',
    ),
    _TripRecord(
      date: '14 Oct 2026',
      time: '06:00 AM',
      title: 'Morning Pickup',
      destination: 'Corporate Office',
      route: 'VT101',
      cab: 'DL1ZD0254',
      status: 'Completed',
    ),
  ];

  List<_TripRecord> get filteredTrips {
    if (selectedFilter == 'All') {
      return trips;
    }

    return trips.where((trip) => trip.status == selectedFilter).toList();
  }

  @override
  Widget build(BuildContext context) {
    final completedCount = trips
        .where((trip) => trip.status == 'Completed')
        .length;

    final cancelledCount = trips
        .where((trip) => trip.status == 'Cancelled')
        .length;

    final visibleTrips = filteredTrips;

    return Scaffold(
      body: GlassBackground(
        child: SafeArea(
          child: SingleChildScrollView(
            physics: const AlwaysScrollableScrollPhysics(),
            padding: const EdgeInsets.fromLTRB(20, 20, 20, 32),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                // Page header
                Row(
                  children: [
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          const Text(
                            'Trip History',
                            style: TextStyle(
                              fontSize: 27,
                              fontWeight: FontWeight.w800,
                              color: AppColors.textPrimary,
                            ),
                          ),
                          const SizedBox(height: 6),
                          const Text(
                            'Review your previous trips',
                            style: TextStyle(
                              fontSize: 13,
                              color: AppColors.textSecondary,
                            ),
                          ),
                        ],
                      ),
                    ),
                    Container(
                      width: 46,
                      height: 46,
                      decoration: BoxDecoration(
                        color: Colors.white.withValues(alpha: 0.8),
                        shape: BoxShape.circle,
                        border: Border.all(color: AppColors.glassBorder),
                      ),
                      child: const Icon(
                        Icons.history_rounded,
                        color: AppColors.primary,
                        size: 24,
                      ),
                    ),
                  ],
                ),

                const SizedBox(height: 24),

                // Summary cards
                Row(
                  children: [
                    Expanded(
                      child: _HistorySummaryCard(
                        title: 'Total Trips',
                        value: '${trips.length}',
                        icon: Icons.directions_car_rounded,
                        color: AppColors.primary,
                      ),
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: _HistorySummaryCard(
                        title: 'Completed',
                        value: '$completedCount',
                        icon: Icons.check_circle_outline_rounded,
                        color: AppColors.success,
                      ),
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: _HistorySummaryCard(
                        title: 'Cancelled',
                        value: '$cancelledCount',
                        icon: Icons.cancel_outlined,
                        color: AppColors.error,
                      ),
                    ),
                  ],
                ),

                const SizedBox(height: 24),

                // Filters
                const Text(
                  'Your trips',
                  style: TextStyle(
                    fontSize: 19,
                    fontWeight: FontWeight.w800,
                    color: AppColors.textPrimary,
                  ),
                ),

                const SizedBox(height: 14),

                Row(
                  children: [
                    _HistoryFilter(
                      label: 'All',
                      selected: selectedFilter == 'All',
                      onTap: () {
                        setState(() => selectedFilter = 'All');
                      },
                    ),
                    const SizedBox(width: 8),
                    _HistoryFilter(
                      label: 'Completed',
                      selected: selectedFilter == 'Completed',
                      onTap: () {
                        setState(() => selectedFilter = 'Completed');
                      },
                    ),
                    const SizedBox(width: 8),
                    _HistoryFilter(
                      label: 'Cancelled',
                      selected: selectedFilter == 'Cancelled',
                      onTap: () {
                        setState(() => selectedFilter = 'Cancelled');
                      },
                    ),
                  ],
                ),

                const SizedBox(height: 18),

                Text(
                  '${visibleTrips.length} trips found',
                  style: const TextStyle(
                    fontSize: 12,
                    color: AppColors.textSecondary,
                  ),
                ),

                const SizedBox(height: 12),

                if (visibleTrips.isEmpty)
                  const GlassCard(
                    child: Center(
                      child: Column(
                        children: [
                          Icon(
                            Icons.history_rounded,
                            size: 42,
                            color: AppColors.textSecondary,
                          ),
                          SizedBox(height: 12),
                          Text(
                            'No trips found',
                            style: TextStyle(
                              fontSize: 15,
                              fontWeight: FontWeight.w700,
                              color: AppColors.textPrimary,
                            ),
                          ),
                        ],
                      ),
                    ),
                  )
                else
                  ...visibleTrips.map(
                    (trip) => Padding(
                      padding: const EdgeInsets.only(bottom: 12),
                      child: _TripHistoryCard(trip: trip),
                    ),
                  ),

                const SizedBox(height: 12),

                const Center(
                  child: Text(
                    'Demo trip history · Sample data only',
                    textAlign: TextAlign.center,
                    style: TextStyle(
                      fontSize: 11,
                      color: AppColors.textSecondary,
                    ),
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _TripRecord {
  final String date;
  final String time;
  final String title;
  final String destination;
  final String route;
  final String cab;
  final String status;

  const _TripRecord({
    required this.date,
    required this.time,
    required this.title,
    required this.destination,
    required this.route,
    required this.cab,
    required this.status,
  });
}

class _HistorySummaryCard extends StatelessWidget {
  final String title;
  final String value;
  final IconData icon;
  final Color color;

  const _HistorySummaryCard({
    required this.title,
    required this.value,
    required this.icon,
    required this.color,
  });

  @override
  Widget build(BuildContext context) {
    return GlassCard(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Icon(icon, color: color, size: 22),
          const SizedBox(height: 12),
          Text(
            value,
            style: const TextStyle(
              fontSize: 23,
              fontWeight: FontWeight.w800,
              color: AppColors.textPrimary,
            ),
          ),
          const SizedBox(height: 4),
          Text(
            title,
            style: const TextStyle(
              fontSize: 10,
              color: AppColors.textSecondary,
            ),
          ),
        ],
      ),
    );
  }
}

class _HistoryFilter extends StatelessWidget {
  final String label;
  final bool selected;
  final VoidCallback onTap;

  const _HistoryFilter({
    required this.label,
    required this.selected,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    return Expanded(
      child: GestureDetector(
        onTap: onTap,
        child: AnimatedContainer(
          duration: const Duration(milliseconds: 180),
          padding: const EdgeInsets.symmetric(vertical: 11),
          decoration: BoxDecoration(
            gradient: selected
                ? const LinearGradient(
                    colors: [AppColors.primary, AppColors.accent],
                  )
                : null,
            color: selected ? null : Colors.white.withValues(alpha: 0.75),
            borderRadius: BorderRadius.circular(20),
            border: Border.all(
              color: selected ? Colors.transparent : AppColors.glassBorder,
            ),
          ),
          child: Center(
            child: Text(
              label,
              style: TextStyle(
                fontSize: 11,
                fontWeight: FontWeight.w600,
                color: selected ? Colors.white : AppColors.textPrimary,
              ),
            ),
          ),
        ),
      ),
    );
  }
}

class _TripHistoryCard extends StatelessWidget {
  final _TripRecord trip;

  const _TripHistoryCard({required this.trip});

  void _showTripDetails(BuildContext context) {
    showDialog<void>(
      context: context,
      builder: (dialogContext) => AlertDialog(
        title: Text(trip.title),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('Date: ${trip.date}'),
            const SizedBox(height: 8),
            Text('Time: ${trip.time}'),
            const SizedBox(height: 8),
            Text('Destination: ${trip.destination}'),
            const SizedBox(height: 8),
            Text('Route: ${trip.route}'),
            const SizedBox(height: 8),
            Text('Vehicle: ${trip.cab}'),
            const SizedBox(height: 8),
            Text('Status: ${trip.status}'),
          ],
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(dialogContext),
            child: const Text('Close'),
          ),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final bool completed = trip.status == 'Completed';
    final Color statusColor = completed ? AppColors.success : AppColors.error;

    return GlassCard(
      padding: const EdgeInsets.all(16),
      child: InkWell(
        borderRadius: BorderRadius.circular(20),
        onTap: () => _showTripDetails(context),
        child: Column(
          children: [
            Row(
              children: [
                Container(
                  width: 46,
                  height: 46,
                  decoration: BoxDecoration(
                    color: AppColors.primary.withValues(alpha: 0.10),
                    borderRadius: BorderRadius.circular(14),
                  ),
                  child: Icon(
                    completed
                        ? Icons.directions_car_rounded
                        : Icons.event_busy_rounded,
                    color: AppColors.primary,
                    size: 23,
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        trip.title,
                        style: const TextStyle(
                          fontSize: 14,
                          fontWeight: FontWeight.w700,
                          color: AppColors.textPrimary,
                        ),
                      ),
                      const SizedBox(height: 5),
                      Text(
                        trip.date,
                        style: const TextStyle(
                          fontSize: 11,
                          color: AppColors.textSecondary,
                        ),
                      ),
                    ],
                  ),
                ),
                Container(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 9,
                    vertical: 6,
                  ),
                  decoration: BoxDecoration(
                    color: statusColor.withValues(alpha: 0.12),
                    borderRadius: BorderRadius.circular(20),
                  ),
                  child: Text(
                    trip.status,
                    style: TextStyle(
                      fontSize: 10,
                      fontWeight: FontWeight.w700,
                      color: statusColor,
                    ),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 16),
            const Divider(color: AppColors.glassBorder),
            const SizedBox(height: 12),
            Row(
              children: [
                const Icon(
                  Icons.access_time_rounded,
                  size: 17,
                  color: AppColors.primary,
                ),
                const SizedBox(width: 8),
                Text(
                  trip.time,
                  style: const TextStyle(
                    fontSize: 12,
                    fontWeight: FontWeight.w600,
                    color: AppColors.textPrimary,
                  ),
                ),
                const Spacer(),
                const Icon(
                  Icons.route_rounded,
                  size: 17,
                  color: AppColors.primary,
                ),
                const SizedBox(width: 6),
                Text(
                  trip.route,
                  style: const TextStyle(
                    fontSize: 12,
                    fontWeight: FontWeight.w600,
                    color: AppColors.textPrimary,
                  ),
                ),
              ],
            ),
            const SizedBox(height: 14),
            Row(
              children: [
                const Icon(
                  Icons.location_on_outlined,
                  size: 18,
                  color: AppColors.textSecondary,
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    trip.destination,
                    style: const TextStyle(
                      fontSize: 12,
                      color: AppColors.textSecondary,
                    ),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 10),
            Row(
              children: [
                const Icon(
                  Icons.directions_car_outlined,
                  size: 18,
                  color: AppColors.textSecondary,
                ),
                const SizedBox(width: 8),
                Text(
                  trip.cab,
                  style: const TextStyle(
                    fontSize: 12,
                    color: AppColors.textSecondary,
                  ),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}
