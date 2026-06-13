import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

class PrivacyScreen extends StatelessWidget {
  const PrivacyScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    final isDark = Theme.of(context).brightness == Brightness.dark;

    return AnnotatedRegion<SystemUiOverlayStyle>(
      value: SystemUiOverlayStyle(
        statusBarColor: Colors.transparent,
        statusBarIconBrightness: isDark ? Brightness.light : Brightness.dark,
        systemNavigationBarColor: Colors.transparent,
        systemNavigationBarIconBrightness: isDark ? Brightness.light : Brightness.dark,
      ),
      child: Scaffold(
        backgroundColor: Theme.of(context).scaffoldBackgroundColor,
        body: SafeArea(
          child: CustomScrollView(
            physics: const BouncingScrollPhysics(),
            slivers: [
              SliverToBoxAdapter(
                child: Padding(
                  padding: const EdgeInsets.fromLTRB(24, 12, 24, 48),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                                              GestureDetector(
                          onTap: () => Navigator.pop(context),
                          child: Container(
                            width: 44,
                            height: 44,
                            decoration: BoxDecoration(
                              color: cs.primary.withOpacity(0.05),
                              shape: BoxShape.circle,
                            ),
                            child: Icon(
                              Icons.arrow_back_ios_new_rounded,
                              size: 18,
                              color: cs.primary.withOpacity(0.7),
                            ),
                          ),
                        ),
                      const SizedBox(height: 48),
                      Text(
                        'Privacy & Legal',
                        style: TextStyle(
                          fontSize: 28,
                          fontWeight: FontWeight.w300,
                          color: cs.primary,
                        ),
                      ),
                      const SizedBox(height: 12),
                      Text(
                        'A professional standard for technical transparency and data ethics.',
                        style: TextStyle(
                          fontSize: 16,
                          fontWeight: FontWeight.w400,
                          color: cs.primary.withOpacity(0.45),
                          height: 1.5,
                        ),
                      ),
                    ],
                  ),
                ),
              ),
              SliverPadding(
                padding: const EdgeInsets.symmetric(horizontal: 24),
                sliver: SliverList(
                  delegate: SliverChildListDelegate([
                    _Section(
                      title: 'CORE PHILOSOPHY',
                      children: [
                        _GuaranteeRow(
                          icon: Icons.auto_awesome_rounded,
                          label: 'Local Intelligence',
                          desc: 'All data processing and reminder generation occurs entirely on your device hardware.',
                          cs: cs,
                        ),
                        _GuaranteeRow(
                          icon: Icons.cloud_off_rounded,
                          label: 'Zero Cloud Integrity',
                          desc: 'No personal data, reminders, or metadata are ever transmitted to external servers.',
                          cs: cs,
                        ),
                      ],
                    ),
                    const SizedBox(height: 56),
                    _Section(
                      title: 'TECHNICAL TRANSPARENCY',
                      children: [
                        _FeatureRow(
                          label: 'Calendar Analysis',
                          desc: 'Analyzes local event data to suggest preparation timings.',
                          cs: cs,
                        ),
                        _FeatureRow(
                          label: 'Notification Filtering',
                          desc: 'Identifies tasks from incoming notifications locally.',
                          cs: cs,
                        ),
                        _FeatureRow(
                          label: 'System Clock',
                          desc: 'Monitors time-based boundaries for quiet hours.',
                          cs: cs,
                        ),
                      ],
                    ),
                    const SizedBox(height: 56),
                    _Section(
                      title: 'LEGAL & OPEN SOURCE',
                      children: [
                        _LegalRow(
                          title: 'Software Licenses',
                          desc: 'View documentation for the open source software that powers AIRA.',
                          onTap: () {
                            showLicensePage(
                              context: context,
                              applicationName: 'AIRA',
                              applicationVersion: '1.0.0',
                              applicationLegalese: '© 2026 AIRA Team\nBuilding the future of on-device agency.',
                            );
                          },
                          cs: cs,
                        ),
                      ],
                    ),
                    const SizedBox(height: 80),
                    _EngineStatus(cs: cs),
                    const SizedBox(height: 40),
                  ]),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _Section extends StatelessWidget {
  final String title;
  final List<Widget> children;

  const _Section({required this.title, required this.children});

  @override
  Widget build(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          title,
          style: TextStyle(
            fontSize: 11,
            fontWeight: FontWeight.w400,
            letterSpacing: 1.2,
            color: cs.primary.withOpacity(0.3),
          ),
        ),
        const SizedBox(height: 24),
        ...children,
      ],
    );
  }
}

class _GuaranteeRow extends StatelessWidget {
  final IconData icon;
  final String label;
  final String desc;
  final ColorScheme cs;

  const _GuaranteeRow({
    required this.icon,
    required this.label,
    required this.desc,
    required this.cs,
  });

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 24),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Container(
            padding: const EdgeInsets.all(10),
            decoration: BoxDecoration(
              color: cs.primary.withOpacity(0.03),
              borderRadius: BorderRadius.circular(12),
            ),
            child: Icon(icon, size: 18, color: cs.primary.withOpacity(0.5)),
          ),
          const SizedBox(width: 16),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  label,
                  style: TextStyle(
                    fontSize: 16,
                    fontWeight: FontWeight.w400,
                    color: cs.primary.withOpacity(0.85),
                  ),
                ),
                const SizedBox(height: 4),
                Text(
                  desc,
                  style: TextStyle(
                    fontSize: 14,
                    fontWeight: FontWeight.w400,
                    color: cs.primary.withOpacity(0.4),
                    height: 1.5,
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _FeatureRow extends StatelessWidget {
  final String label;
  final String desc;
  final ColorScheme cs;

  const _FeatureRow({
    required this.label,
    required this.desc,
    required this.cs,
  });

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 20),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.center,
        children: [
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  label,
                  style: TextStyle(
                    fontSize: 15,
                    fontWeight: FontWeight.w400,
                    color: cs.primary.withOpacity(0.7),
                  ),
                ),
                const SizedBox(height: 2),
                Text(
                  desc,
                  style: TextStyle(
                    fontSize: 13,
                    fontWeight: FontWeight.w400,
                    color: cs.primary.withOpacity(0.35),
                  ),
                ),
              ],
            ),
          ),
          Icon(Icons.check_circle_outline_rounded, size: 16, color: cs.primary.withOpacity(0.2)),
        ],
      ),
    );
  }
}

class _LegalRow extends StatelessWidget {
  final String title;
  final String desc;
  final VoidCallback onTap;
  final ColorScheme cs;

  const _LegalRow({
    required this.title,
    required this.desc,
    required this.onTap,
    required this.cs,
  });

  @override
  Widget build(BuildContext context) {
    return InkWell(
      onTap: onTap,
      borderRadius: BorderRadius.circular(16),
      child: Container(
        padding: const EdgeInsets.symmetric(vertical: 16, horizontal: 16),
        decoration: BoxDecoration(
          border: Border.all(color: cs.primary.withOpacity(0.06)),
          borderRadius: BorderRadius.circular(16),
        ),
        child: Row(
          children: [
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    title,
                    style: TextStyle(
                      fontSize: 16,
                      fontWeight: FontWeight.w400,
                      color: cs.primary.withOpacity(0.8),
                    ),
                  ),
                  const SizedBox(height: 4),
                  Text(
                    desc,
                    style: TextStyle(
                      fontSize: 13,
                      fontWeight: FontWeight.w400,
                      color: cs.primary.withOpacity(0.4),
                    ),
                  ),
                ],
              ),
            ),
            Icon(Icons.arrow_forward_ios_rounded, size: 14, color: cs.primary.withOpacity(0.2)),
          ],
        ),
      ),
    );
  }
}

class _EngineStatus extends StatelessWidget {
  final ColorScheme cs;
  const _EngineStatus({required this.cs});

  @override
  Widget build(BuildContext context) {
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.symmetric(vertical: 24),
      child: Column(
        children: [
          Text(
            'AIRA INTELLIGENCE ENGINE v1.0',
            style: TextStyle(
              fontSize: 10,
              fontWeight: FontWeight.w700,
              letterSpacing: 1.5,
              color: cs.primary.withOpacity(0.2),
            ),
          ),
          const SizedBox(height: 8),
          Text(
            'Securely operating on local hardware',
            style: TextStyle(
              fontSize: 12,
              fontWeight: FontWeight.w400,
              color: cs.primary.withOpacity(0.35),
            ),
          ),
        ],
      ),
    );
  }
}
