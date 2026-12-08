import 'dart:convert';
import 'package:http/http.dart' as http;
import 'package:flutter/material.dart';

import '../../theme/app_colors.dart';
import '../../widgets/glass_background.dart';
import '../../widgets/glass_card.dart';
import '../notifications/notifications_screen.dart';
import '../trip/trip_history_screen.dart';

class ProfileScreen extends StatefulWidget {
  final String employeeCode;
  final String fullName;
  final String role;


  const ProfileScreen({
    super.key,
    required this.employeeCode,
    required this.fullName,
    required this.role,
  });

  @override
State<ProfileScreen> createState() => _ProfileScreenState();
}

class _ProfileScreenState extends State<ProfileScreen> {

Map<String, dynamic>? employeeData;
  bool isLoading = true;
  String? errorMessage;

  @override
void initState() {
  super.initState();
  fetchEmployeeDetails();
}

Future<void> fetchEmployeeDetails() async {
  try {
    final response = await http.get(
      Uri.parse(
        'http://localhost:8080/api/employees/code/${widget.employeeCode}',
      ),
    );

    if (response.statusCode == 200) {
      setState(() {
        employeeData = jsonDecode(response.body);
        isLoading = false;
      });
    } else {
      setState(() {
        errorMessage = 'Failed to load employee details';
        isLoading = false;
      });
    }
  } catch (e) {
    setState(() {
      errorMessage = 'Unable to connect to the server';
      isLoading = false;
    });
  }
}

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      body: GlassBackground(
        child: SingleChildScrollView(
          physics: const AlwaysScrollableScrollPhysics(),
          padding: const EdgeInsets.fromLTRB(20, 24, 20, 30),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const Text(
                'My Profile',
                style: TextStyle(
                  fontSize: 28,
                  fontWeight: FontWeight.w800,
                  color: AppColors.textPrimary,
                ),
              ),
              const SizedBox(height: 6),
              const Text(
                'Manage your personal information',
                style: TextStyle(color: AppColors.textSecondary, fontSize: 13),
              ),
              const SizedBox(height: 26),

              // Employee information
              GlassCard(
                child: SizedBox(
                  width: double.infinity,
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.center,
                    children: [
                      Container(
                        width: 86,
                        height: 86,
                        decoration: const BoxDecoration(
                          shape: BoxShape.circle,
                          gradient: LinearGradient(
                            colors: [AppColors.primary, AppColors.accent],
                          ),
                        ),
                        child: const Icon(
                          Icons.person_rounded,
                          color: Colors.white,
                          size: 48,
                        ),
                      ),
                      const SizedBox(height: 14),
                       Text(
                        widget.fullName,
                        style: TextStyle(
                          fontSize: 21,
                          fontWeight: FontWeight.w800,
                          color: AppColors.textPrimary,
                        ),
                      ),
                      const SizedBox(height: 5),
                      Text(
                        'Employee ID: ${widget.employeeCode}',
                        style: TextStyle(
                          fontSize: 13,
                          color: AppColors.textSecondary,
                        ),
                      ),
                      const SizedBox(height: 12),
                      Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 12,
                          vertical: 6,
                        ),
                        decoration: BoxDecoration(
                          color: AppColors.success.withValues(alpha: 0.12),
                          borderRadius: BorderRadius.circular(20),
                        ),
                        child:  Text(
                          widget.role.replaceAll('_', ' '),
                          style: TextStyle(
                            color: AppColors.success,
                            fontWeight: FontWeight.w600,
                            fontSize: 12,
                          ),
                        ),
                      ), 
                    ],
                  ),
                ),
              ),

              const SizedBox(height: 24),

              const Text(
                'Personal Information',
                style: TextStyle(
                  fontSize: 17,
                  fontWeight: FontWeight.w700,
                  color: AppColors.textPrimary,
                ),
              ),
              const SizedBox(height: 12),

               GlassCard(
                child: Column(
                  children: [
                    _ProfileInfoRow(
                      icon: Icons.badge_outlined,
                      label: 'Employee ID',
                      value: widget.employeeCode
                    ),
                    Divider(height: 24, color: AppColors.glassBorder),
                    _ProfileInfoRow(
                      icon: Icons.email_outlined,
                      label: 'Email Address',
                      value: isLoading
    ? 'Loading...'
    : (employeeData?['email']?.toString() ?? 'Not available'),
                    ),
                    Divider(height: 24, color: AppColors.glassBorder),
                    _ProfileInfoRow(
                      icon: Icons.phone_outlined,
                      label: 'Phone Number',
                      value: isLoading
    ? 'Loading...'
    : (employeeData?['phone']?.toString() ?? 'Not available'),
                    ),
                    Divider(height: 24, color: AppColors.glassBorder),
                    _ProfileInfoRow(
                      icon: Icons.location_on_outlined,
                      label: 'Pickup Location',
                      value: isLoading
    ? 'Loading...'
    : (employeeData?['pickupAreaName']?.toString() ?? 'Not available'),
                    ),
                  ],
                ),
              ),

              const SizedBox(height: 24),

              const Text(
                'Preferences & Support',
                style: TextStyle(
                  fontSize: 17,
                  fontWeight: FontWeight.w700,
                  color: AppColors.textPrimary,
                ),
              ),
              const SizedBox(height: 12),

              GlassCard(
                padding: EdgeInsets.zero,
                child: Column(
                  children: [
                    _ProfileMenuRow(
                      icon: Icons.history_rounded,
                      title: 'Trip History',
                      onTap: () {
                        Navigator.push(
                          context,
                          MaterialPageRoute(
                            builder: (context) => const TripHistoryScreen(),
                          ),
                        );
                      },
                    ),
                    const Divider(height: 1, color: AppColors.glassBorder),
                    _ProfileMenuRow(
                      icon: Icons.notifications_none_rounded,
                      title: 'Notifications',
                      onTap: () {
                        Navigator.push(
                          context,
                          MaterialPageRoute(
                            builder: (context) => const NotificationsScreen(),
                          ),
                        );
                      },
                    ),
                    const Divider(height: 1, color: AppColors.glassBorder),
                    _ProfileMenuRow(
                      icon: Icons.help_outline_rounded,
                      title: 'Help & Support',
                      onTap: () => _showMessage(context, 'Help & Support'),
                    ),
                    const Divider(height: 1, color: AppColors.glassBorder),
                    _ProfileMenuRow(
                      icon: Icons.privacy_tip_outlined,
                      title: 'Privacy Policy',
                      onTap: () => _showMessage(context, 'Privacy Policy'),
                    ),
                    const Divider(height: 1, color: AppColors.glassBorder),
                    _ProfileMenuRow(
                      icon: Icons.logout_rounded,
                      title: 'Log Out',
                      iconColor: AppColors.error,
                      onTap: () => _showLogoutDialog(context),
                    ),
                  ],
                ),
              ),

              const SizedBox(height: 20),
              const Center(
                child: Text(
                  'Employee Transport • Demo Version',
                  style: TextStyle(
                    color: AppColors.textSecondary,
                    fontSize: 11,
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }

  static void _showMessage(BuildContext context, String title) {
    ScaffoldMessenger.of(
      context,
    ).showSnackBar(SnackBar(content: Text('$title will be connected later.')));
  }

  static void _showLogoutDialog(BuildContext context) {
    showDialog<void>(
      context: context,
      builder: (dialogContext) => AlertDialog(
        title: const Text('Log Out?'),
        content: const Text(
          'Are you sure you want to log out of your employee account?',
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(dialogContext),
            child: const Text('Cancel'),
          ),
          ElevatedButton(
            onPressed: () {
              Navigator.pop(dialogContext);

              Navigator.of(
                context,
              ).pushNamedAndRemoveUntil('/', (route) => false);
            },
            child: const Text('Log Out'),
          ),
        ],
      ),
    );
  }
}

class _ProfileInfoRow extends StatelessWidget {
  final IconData icon;
  final String label;
  final String value;

  const _ProfileInfoRow({
    required this.icon,
    required this.label,
    required this.value,
  });

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        Icon(icon, color: AppColors.primary, size: 22),
        const SizedBox(width: 12),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                label,
                style: const TextStyle(
                  color: AppColors.textSecondary,
                  fontSize: 12,
                ),
              ),
              const SizedBox(height: 4),
              Text(
                value,
                style: const TextStyle(
                  color: AppColors.textPrimary,
                  fontSize: 13,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }
}

class _ProfileMenuRow extends StatelessWidget {
  final IconData icon;
  final String title;
  final Color? iconColor;
  final VoidCallback onTap;

  const _ProfileMenuRow({
    required this.icon,
    required this.title,
    this.iconColor,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    return Material(
      color: Colors.transparent,
      child: ListTile(
        tileColor: Colors.transparent,
        onTap: onTap,
        contentPadding: const EdgeInsets.symmetric(horizontal: 18, vertical: 3),
        leading: Icon(icon, color: iconColor ?? AppColors.primary),
        title: Text(
          title,
          style: const TextStyle(
            color: AppColors.textPrimary,
            fontSize: 14,
            fontWeight: FontWeight.w600,
          ),
        ),

        trailing: const Icon(
          Icons.chevron_right_rounded,
          color: AppColors.textSecondary,
        ),
      ),
    );
  }
}
