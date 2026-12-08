import 'package:flutter/material.dart';

import '../../theme/app_colors.dart';
import '../../widgets/glass_background.dart';
import '../../widgets/glass_button.dart';
import '../../widgets/glass_card.dart';
import '../main/employee_main_screen.dart';
import 'dart:convert';
import 'package:http/http.dart' as http;
import 'registration_screen.dart';

class LoginScreen extends StatefulWidget {
  const LoginScreen({super.key});

  @override
  State<LoginScreen> createState() => _LoginScreenState();
}

class _LoginScreenState extends State<LoginScreen> {
  final TextEditingController employeeIdController =
  TextEditingController();

  final TextEditingController passwordController =
  TextEditingController();

  bool obscurePassword = true;
  bool isLoading = false;

  @override
  void dispose() {
    employeeIdController.dispose();
    passwordController.dispose();
    super.dispose();
  }

  
Future<void> login() async {
  if (isLoading) return;

  final employeeId = employeeIdController.text.trim();
  final password = passwordController.text;

  if (employeeId.isEmpty || password.isEmpty) {
    ScaffoldMessenger.of(context).showSnackBar(
      const SnackBar(
        content: Text('Please enter Employee ID and password'),
      ),
    );
    return;
  }

  setState(() {
    isLoading = true;
  });

  try {
    final response = await http
        .post(
          Uri.parse('http://localhost:8080/api/auth/login'),
          headers: {'Content-Type': 'application/json'},
          body: jsonEncode({
            'employeeCode': employeeId,
            'password': password,
          }),
        )
        .timeout(const Duration(seconds: 15));

    if (!mounted) return;

    if (response.statusCode >= 200 && response.statusCode < 300) {
      final responseData = jsonDecode(response.body);

      if (responseData is Map &&
          responseData['employeeCode'] != null &&
          responseData['role'] != null) {
        Navigator.pushReplacement(
  context,
  MaterialPageRoute(
    builder: (context) => EmployeeMainScreen(
      employeeCode: responseData['employeeCode'].toString(),
      fullName: responseData['fullName'].toString(),
      role: responseData['role'].toString(),
    ),
  ),
);
      } else {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(
            content: Text('Unexpected response from the server'),
          ),
        );
      }
    } else {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            response.statusCode == 401
                ? 'Invalid Employee ID or password'
                : 'Login failed. Please try again.',
          ),
        ),
      );
    }
  } catch (e) {
    if (!mounted) return;

    ScaffoldMessenger.of(context).showSnackBar(
      const SnackBar(
        content: Text(
          'Cannot connect to the server. Check that the backend is running.',
        ),
      ),
    );
  } finally {
    if (mounted) {
      setState(() {
        isLoading = false;
      });
    }
  }
}
  @override
  Widget build(BuildContext context) {
    return Scaffold(
      body: GlassBackground(
        child: Center(
          child: SingleChildScrollView(
            padding: const EdgeInsets.symmetric(
              horizontal: 24,
              vertical: 32,
            ),
            child: ConstrainedBox(
              constraints: const BoxConstraints(
                maxWidth: 420,
              ),
              child: Column(
                children: [
                  // App logo
                  Container(
                    width: 82,
                    height: 82,
                    decoration: BoxDecoration(
                      shape: BoxShape.circle,
                      gradient: const LinearGradient(
                        colors: [
                          AppColors.primary,
                          AppColors.accent,
                        ],
                      ),
                      boxShadow: const [
                        BoxShadow(
                          color: AppColors.shadow,
                          blurRadius: 24,
                          offset: Offset(0, 10),
                        ),
                      ],
                    ),
                    child: const Icon(
                      Icons.directions_bus_rounded,
                      color: Colors.white,
                      size: 42,
                    ),
                  ),

                  const SizedBox(height: 24),

                  // Title
                  const Text(
                    'Employee Transport',
                    textAlign: TextAlign.center,
                    style: TextStyle(
                      fontSize: 28,
                      fontWeight: FontWeight.w700,
                      color: AppColors.textPrimary,
                    ),
                  ),

                  const SizedBox(height: 8),

                  const Text(
                    'Your journey, simplified.',
                    textAlign: TextAlign.center,
                    style: TextStyle(
                      fontSize: 15,
                      color: AppColors.textSecondary,
                    ),
                  ),

                  const SizedBox(height: 32),

                  // Login glass card
                  GlassCard(
                    padding: const EdgeInsets.all(24),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        const Text(
                          'Welcome back',
                          style: TextStyle(
                            fontSize: 22,
                            fontWeight: FontWeight.w700,
                            color: AppColors.textPrimary,
                          ),
                        ),

                        const SizedBox(height: 6),

                        const Text(
                          'Sign in to manage your trips',
                          style: TextStyle(
                            fontSize: 14,
                            color: AppColors.textSecondary,
                          ),
                        ),

                        const SizedBox(height: 24),

                        // Employee ID
                        TextField(
                          controller: employeeIdController,
                          textInputAction: TextInputAction.next,
                          decoration: const InputDecoration(
                            labelText: 'Employee ID',
                            hintText: 'Enter your employee ID',
                            prefixIcon: Icon(
                              Icons.person_outline_rounded,
                            ),
                          ),
                        ),
                          
                        const SizedBox(height: 16),

                        // Password
                        TextField(
                          controller: passwordController,
                          obscureText: obscurePassword,
                          textInputAction: TextInputAction.done,
                          onSubmitted: (_) => login(),
                          decoration: InputDecoration(
                            labelText: 'Password',
                            hintText: 'Enter your password',
                            prefixIcon: const Icon(
                              Icons.lock_outline_rounded,
                            ),
                            suffixIcon: IconButton(
                              onPressed: () {
                                setState(() {
                                  obscurePassword = !obscurePassword;
                                });
                              },
                              icon: Icon(
                                obscurePassword
                                    ? Icons.visibility_outlined
                                    : Icons.visibility_off_outlined,
                              ),
                            ),
                          ),
                        ),

                        const SizedBox(height: 24),

                        // Login button
                       
 // Login button
 GlassButton(
   text: isLoading ? 'Signing In...' : 'Sign In',
   icon: isLoading
       ? Icons.hourglass_top_rounded
       : Icons.arrow_forward_rounded,
   onPressed: login,
 ),

 if (isLoading) ...[
   const SizedBox(height: 12),
   const Center(
     child: CircularProgressIndicator(),
   ),
 ],
                       const SizedBox(height: 12),

TextButton(
  onPressed: isLoading
      ? null
      : () {
          Navigator.push(
            context,
            MaterialPageRoute(
              builder: (context) => const RegistrationScreen(),
            ),
          );
        },
  child: const Text(
    'New employee? Create Account',
  ),
),
 
                        const SizedBox(height: 16),

                        const Center(
                          child: Text(
                            'Use your company credentials to continue',
                            textAlign: TextAlign.center,
                            style: TextStyle(
                              fontSize: 12,
                              color: AppColors.textSecondary,
                            ),
                          ),
                        ),
                      ],
                    ),
                  ),

                  const SizedBox(height: 24),

                  const Text(
                    'Employee Transportation System',
                    textAlign: TextAlign.center,
                    style: TextStyle(
                      fontSize: 12,
                      color: AppColors.textSecondary,
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}