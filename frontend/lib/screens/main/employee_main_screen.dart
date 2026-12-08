import 'package:flutter/material.dart';
import '../route/route_screen.dart';
import '../../theme/app_colors.dart';
import '../home/dashboard_screen.dart';
import '../trip/my_trip_screen.dart';
import '../profile/profile_screen.dart';


class EmployeeMainScreen extends StatefulWidget {
  final String employeeCode;
  final String fullName;
  final String role;

  const EmployeeMainScreen({
    super.key,
    required this.employeeCode,
    required this.fullName,
    required this.role,
  });

  @override
  State<EmployeeMainScreen> createState() => _EmployeeMainScreenState();
}

class _EmployeeMainScreenState extends State<EmployeeMainScreen> {
  int selectedIndex = 0;

  late final List<Widget> screens = [
  const DashboardScreen(),
  const MyTripScreen(),
  const RouteScreen(),
  ProfileScreen(
    employeeCode: widget.employeeCode,
    fullName: widget.fullName,
    role: widget.role,
  ),
];

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      extendBody: true,
        body: SafeArea(
          bottom: false,
          child: IndexedStack(
            index: selectedIndex,
            children: screens,
          ),
        ),

      bottomNavigationBar: SafeArea(
        minimum: const EdgeInsets.fromLTRB(16, 0, 16, 16),
        child: Container(
          height: 70,
          decoration: BoxDecoration(
            color: Colors.white.withValues(alpha: 0.88),
            borderRadius: BorderRadius.circular(24),
            border: Border.all(
              color: AppColors.glassBorder,
            ),
            boxShadow: const [
              BoxShadow(
                color: AppColors.shadow,
                blurRadius: 20,
                offset: Offset(0, 8),
              ),
            ],
          ),
          child: Row(
            mainAxisAlignment: MainAxisAlignment.spaceAround,
            children: [
              _NavigationItem(
                icon: Icons.home_rounded,
                label: 'Home',
                selected: selectedIndex == 0,
                onTap: () {
                  setState(() {
                    selectedIndex = 0;
                  });
                },
              ),
              _NavigationItem(
                icon: Icons.directions_car_rounded,
                label: 'My Trip',
                selected: selectedIndex == 1,
                onTap: () {
                  setState(() {
                    selectedIndex = 1;
                  });
                },
              ),
              _NavigationItem(
                icon: Icons.route_rounded,
                label: 'Route',
                selected: selectedIndex == 2,
                onTap: () {
                  setState(() {
                    selectedIndex = 2;
                  });
                },
              ),
              _NavigationItem(
                icon: Icons.person_rounded,
                label: 'Profile',
                selected: selectedIndex == 3,
                onTap: () {
                  setState(() {
                    selectedIndex = 3;
                  });
                },
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _NavigationItem extends StatelessWidget {
  final IconData icon;
  final String label;
  final bool selected;
  final VoidCallback onTap;

  const _NavigationItem({
    required this.icon,
    required this.label,
    required this.selected,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    return Expanded(
      child: GestureDetector(
        onTap: onTap,
        behavior: HitTestBehavior.opaque,
        child: Column(
          mainAxisAlignment: MainAxisAlignment.center,
          children: [
            Icon(
              icon,
              size: 23,
              color: selected
                  ? AppColors.primary
                  : AppColors.textSecondary,
            ),
            const SizedBox(height: 4),
            Text(
              label,
              style: TextStyle(
                fontSize: 11,
                fontWeight:
                selected ? FontWeight.w700 : FontWeight.w500,
                color: selected
                    ? AppColors.primary
                    : AppColors.textSecondary,
              ),
            ),
          ],
        ),
      ),
    );
  }
}