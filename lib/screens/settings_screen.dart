import 'package:flutter/material.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'privacy_screen.dart';
import 'dart:ui';

class SettingsScreen extends StatefulWidget {
  const SettingsScreen({
    super.key,
  });

  @override
  State<SettingsScreen> createState() => _SettingsScreenState();
}

class _SettingsScreenState extends State<SettingsScreen> {
  static const _channel = MethodChannel('co.aira.app/reminders');

  int _retentionDays = 30;
  bool _earlyWarnings = true;
  bool _calendarIntelligence = false;
  bool _notificationIntelligence = false;
  bool _changed = false;

  @override
  void initState() {
    super.initState();
    _loadSettings();
  }

  Future<void> _loadSettings() async {
    final isIOS = defaultTargetPlatform == TargetPlatform.iOS;
    try {
      final retVal = await _channel.invokeMethod('getHistoryRetention');
      final earlyVal = await _channel.invokeMethod('getEarlyDeadlineWarnings');
      var calendarVal = await _channel.invokeMethod('getCalendarIntelligence') ?? false;
      
      bool? notificationVal;
      if (!isIOS) {
        notificationVal = await _channel.invokeMethod('getNotificationIntelligence') ?? false;
      }

      if (mounted) {
        setState(() {
          if (retVal != null) _retentionDays = retVal as int;
          if (earlyVal != null) _earlyWarnings = earlyVal as bool;
          _calendarIntelligence = calendarVal;
          if (notificationVal != null) _notificationIntelligence = notificationVal;
        });
      }
    } catch (_) {}
  }



  Future<void> _pickRetention() async {
    final cs = Theme.of(context).colorScheme;
    final options = [
      {'label': '7 Days', 'val': 7},
      {'label': '15 Days', 'val': 15},
      {'label': '30 Days', 'val': 30},
      {'label': 'Never', 'val': 0},
    ];

    final picked = await showModalBottomSheet<int>(
      context: context,
      backgroundColor: cs.surface,
      shape: const RoundedRectangleBorder(
        borderRadius: BorderRadius.vertical(top: Radius.circular(32)),
      ),
      builder: (ctx) {
        return SafeArea(
          child: Padding(
            padding: const EdgeInsets.symmetric(vertical: 24),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Container(
                  width: 40,
                  height: 4,
                  margin: const EdgeInsets.only(bottom: 24),
                  decoration: BoxDecoration(
                    color: cs.primary.withOpacity(0.1),
                    borderRadius: BorderRadius.circular(2),
                  ),
                ),
                Text(
                  'HISTORY RETENTION',
                  style: TextStyle(
                    fontSize: 12,
                    fontWeight: FontWeight.w600,
                    letterSpacing: 2.5,
                    color: cs.primary.withOpacity(0.4),
                  ),
                ),
                const SizedBox(height: 16),
                ...options.map((opt) {
                  final v = opt['val'] as int;
                  final selected = v == _retentionDays;
                  return InkWell(
                    onTap: () => Navigator.pop(ctx, v),
                    child: Container(
                      width: double.infinity,
                      padding: const EdgeInsets.symmetric(vertical: 20),
                      child: Text(
                        opt['label'] as String,
                        textAlign: TextAlign.center,
                        style: TextStyle(
                          fontSize: 18,
                          fontWeight: selected ? FontWeight.w600 : FontWeight.w400,
                          color: selected ? cs.primary : cs.primary.withOpacity(0.5),
                          letterSpacing: 0.5,
                        ),
                      ),
                    ),
                  );
                }),
              ],
            ),
          ),
        );
      },
    );

    if (picked != null && picked != _retentionDays) {
      setState(() => _retentionDays = picked);
      try {
        await _channel.invokeMethod('setHistoryRetention', {'days': picked});
      } catch (_) {}
    }
  }

  Future<void> _toggleEarlyWarnings(bool value) async {
    setState(() => _earlyWarnings = value);
    try {
      await _channel.invokeMethod('setEarlyDeadlineWarnings', {
        'enabled': value,
      });
    } catch (_) {}
  }

  Future<void> _toggleCalendarIntelligence(bool value) async {
    if (value) {
      final granted = await _channel.invokeMethod('checkCalendarPermission');
      if (!granted) {
        await _channel.invokeMethod('requestCalendarPermission');
      }
    }
    setState(() {
      _calendarIntelligence = value;
      _changed = true;
    });
    try {
      await _channel.invokeMethod('setCalendarIntelligence', {
        'enabled': value,
      });
    } catch (_) {}
  }

  Future<void> _toggleNotificationIntelligence(bool value) async {
    if (value) {
      final granted = await _channel.invokeMethod('checkNotificationAccess');
      if (!granted) {
        await _channel.invokeMethod('requestNotificationAccess');
      }
    }
    setState(() {
      _notificationIntelligence = value;
      _changed = true;
    });
    try {
      await _channel.invokeMethod('setNotificationIntelligence', {
        'enabled': value,
      });
    } catch (_) {}
  }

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
        systemNavigationBarContrastEnforced: false,
      ),
      child: PopScope(
        canPop: true,
        child: Scaffold(
          backgroundColor: Theme.of(context).scaffoldBackgroundColor,
          body: SafeArea(
            child: CustomScrollView(
              physics: const BouncingScrollPhysics(),
              slivers: [
                SliverToBoxAdapter(
                  child: Padding(
                    padding: const EdgeInsets.fromLTRB(24, 12, 24, 0),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        GestureDetector(
                          onTap: () => Navigator.pop(context, _changed),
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
                        const SizedBox(height: 32),
                        Text(
                          'Settings',
                          style: TextStyle(
                            fontSize: 28,
                            fontWeight: FontWeight.w300,
                            color: cs.primary,
                          ),
                        ),
                        const SizedBox(height: 40),
                      ],
                    ),
                  ),
                ),
                SliverPadding(
                  padding: const EdgeInsets.symmetric(horizontal: 24),
                  sliver: SliverList(
                    delegate: SliverChildListDelegate([
                      
                      _SectionHeader(title: 'DATA MANAGEMENT', icon: Icons.storage_rounded, cs: cs),
                      _SettingsCard(
                        onTap: _pickRetention,
                        child: Row(
                          crossAxisAlignment: CrossAxisAlignment.center,
                          children: [
                            Expanded(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Text(
                                    'History Retention',
                                    style: TextStyle(
                                      fontSize: 17,
                                      fontWeight: FontWeight.w400,
                                      color: cs.primary,
                                    ),
                                  ),
                                  const SizedBox(height: 4),
                                  Text(
                                    'Auto-delete completed reminders after a period',
                                    style: TextStyle(
                                      fontSize: 13,
                                      fontWeight: FontWeight.w400,
                                      color: cs.primary.withOpacity(0.4),
                                      height: 1.3,
                                    ),
                                  ),
                                ],
                              ),
                            ),
                            const SizedBox(width: 16),
                            Text(
                              _retentionDays == 0 ? 'Never' : '${_retentionDays}d',
                              style: TextStyle(
                                fontSize: 17,
                                fontWeight: FontWeight.w600,
                                color: cs.primary.withOpacity(0.7),
                              ),
                            ),
                            const SizedBox(width: 8),
                            Icon(
                              Icons.chevron_right_rounded,
                              size: 20,
                              color: cs.primary.withOpacity(0.2),
                            ),
                          ],
                        ),
                        cs: cs,
                      ),
                      const SizedBox(height: 40),

                      _SectionHeader(title: 'INTELLIGENCE', icon: Icons.auto_awesome_rounded, cs: cs),
                      _SettingsCard(
                        padding: EdgeInsets.zero,
                        child: Column(
                          children: [
                            _IntelligenceSwitch(
                              name: 'Early Deadline Warnings',
                              description: 'Proactive reminders before important deadlines.',
                              icon: Icons.notifications_active_rounded,
                              value: _earlyWarnings,
                              onChanged: _toggleEarlyWarnings,
                              cs: cs,
                            ),
                            _Divider(cs: cs),
                            _IntelligenceSwitch(
                              name: 'Smart Event Alerts',
                              description: 'Auto-alerts based on your calendar events.',
                              icon: Icons.calendar_today_rounded,
                              value: _calendarIntelligence,
                              onChanged: _toggleCalendarIntelligence,
                              cs: cs,
                            ),
                            if (Theme.of(context).platform != TargetPlatform.iOS) ...[
                              _Divider(cs: cs),
                              _IntelligenceSwitch(
                                name: 'Notification Context',
                                description: 'Suggest reminders from incoming notifications.',
                                icon: Icons.psychology_rounded,
                                value: _notificationIntelligence,
                                onChanged: _toggleNotificationIntelligence,
                                cs: cs,
                              ),
                            ],
                          ],
                        ),
                        cs: cs,
                      ),
                      const SizedBox(height: 40),

                      if (Theme.of(context).platform != TargetPlatform.iOS) ...[
                        _SectionHeader(title: 'WIDGETS', icon: Icons.widgets_rounded, cs: cs),
                        _SettingsCard(
                          padding: EdgeInsets.zero,
                          child: Column(
                            children: [
                              _WidgetEntry(
                                name: 'AIRA Glance',
                                description: 'Intelligent助理 overview at a glance',
                                icon: Icons.auto_awesome_rounded,
                                onAdd: () => _pinWidget('glance'),
                                cs: cs,
                              ),
                              _Divider(cs: cs),
                              _WidgetEntry(
                                name: 'AIRA Reminders',
                                description: 'Upcoming tasks on your home screen',
                                icon: Icons.view_agenda_rounded,
                                onAdd: () => _pinWidget('reminder'),
                                cs: cs,
                              ),
                              _Divider(cs: cs),
                              _WidgetEntry(
                                name: 'AIRA Voice',
                                description: 'Quick voice capture widget',
                                icon: Icons.mic_rounded,
                                onAdd: () => _pinWidget('voice'),
                                cs: cs,
                              ),
                              _Divider(cs: cs),
                              _WidgetEntry(
                                name: 'AIRA Quick',
                                description: 'Instant text capture widget',
                                icon: Icons.electric_bolt_rounded,
                                onAdd: () => _pinWidget('quick'),
                                cs: cs,
                              ),
                            ],
                          ),
                          cs: cs,
                        ),
                        const SizedBox(height: 60),
                      ],
                      const SizedBox(height: 40),
                      Center(
                        child: TextButton(
                          onPressed: () {
                            Navigator.push(
                              context,
                              MaterialPageRoute(builder: (_) => const PrivacyScreen()),
                            );
                          },
                          style: TextButton.styleFrom(
                            padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 12),
                            shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
                          ),
                          child: Text(
                            'Privacy & Legal',
                            style: TextStyle(
                              fontSize: 13,
                              fontWeight: FontWeight.w400,
                              color: cs.primary.withOpacity(0.3),
                              letterSpacing: 0.5,
                            ),
                          ),
                        ),
                      ),
                      const SizedBox(height: 40),
                    ]),
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }

  Future<void> _pinWidget(String provider) async {
    try {
      await _channel.invokeMethod('requestPinWidget', {'provider': provider});
    } catch (_) {}
  }
}

class _SectionHeader extends StatelessWidget {
  final String title;
  final IconData icon;
  final ColorScheme cs;

  const _SectionHeader({required this.title, required this.icon, required this.cs});

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(left: 4, bottom: 12),
      child: Row(
        children: [
          Icon(icon, size: 14, color: cs.primary.withOpacity(0.4)),
          const SizedBox(width: 8),
          Text(
            title,
            style: TextStyle(
              fontSize: 11,
              fontWeight: FontWeight.w400,
              letterSpacing: 1.5,
              color: cs.primary.withOpacity(0.4),
            ),
          ),
        ],
      ),
    );
  }
}

class _SettingsCard extends StatelessWidget {
  final Widget child;
  final ColorScheme cs;
  final VoidCallback? onTap;
  final EdgeInsetsGeometry padding;

  const _SettingsCard({
    required this.child,
    required this.cs,
    this.onTap,
    this.padding = const EdgeInsets.all(20),
  });

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: onTap,
      child: Container(
        padding: padding,
        decoration: BoxDecoration(
          color: cs.primary.withOpacity(0.03),
          borderRadius: BorderRadius.circular(24),
        ),
        child: child,
      ),
    );
  }
}

class _Divider extends StatelessWidget {
  final ColorScheme cs;
  const _Divider({required this.cs});

  @override
  Widget build(BuildContext context) {
    return Container(
      margin: const EdgeInsets.symmetric(horizontal: 20),
      height: 1,
      color: cs.primary.withOpacity(0.04),
    );
  }
}


class _WidgetEntry extends StatelessWidget {
  final String name;
  final String description;
  final IconData icon;
  final VoidCallback onAdd;
  final ColorScheme cs;

  const _WidgetEntry({
    required this.name,
    required this.description,
    required this.icon,
    required this.onAdd,
    required this.cs,
  });

  @override
  Widget build(BuildContext context) {
    return InkWell(
      onTap: onAdd,
      borderRadius: BorderRadius.circular(24),
      child: Padding(
        padding: const EdgeInsets.all(20),
        child: Row(
          children: [
            Container(
              padding: const EdgeInsets.all(12),
              decoration: BoxDecoration(
                color: cs.primary.withOpacity(0.05),
                shape: BoxShape.circle,
              ),
              child: Icon(icon, size: 20, color: cs.primary.withOpacity(0.6)),
            ),
            const SizedBox(width: 16),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    name,
                    style: TextStyle(
                      fontSize: 16,
                      fontWeight: FontWeight.w400,
                      color: cs.primary,
                    ),
                  ),
                  const SizedBox(height: 2),
                  Text(
                    description,
                    style: TextStyle(
                      fontSize: 12,
                      fontWeight: FontWeight.w400,
                      color: cs.primary.withOpacity(0.4),
                    ),
                  ),
                ],
              ),
            ),
            Icon(Icons.add_circle_outline_rounded, color: cs.primary.withOpacity(0.3)),
          ],
        ),
      ),
    );
  }
}

class _IntelligenceSwitch extends StatelessWidget {
  final String name;
  final String description;
  final IconData icon;
  final bool value;
  final ValueChanged<bool> onChanged;
  final ColorScheme cs;

  const _IntelligenceSwitch({
    required this.name,
    required this.description,
    required this.icon,
    required this.value,
    required this.onChanged,
    required this.cs,
  });

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.all(20),
      child: Row(
        children: [
          Icon(icon, size: 22, color: cs.primary.withOpacity(0.5)),
          const SizedBox(width: 16),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  name,
                  style: TextStyle(
                    fontSize: 16,
                    fontWeight: FontWeight.w400,
                    color: cs.primary,
                  ),
                ),
                const SizedBox(height: 4),
                Text(
                  description,
                  style: TextStyle(
                    fontSize: 12,
                    fontWeight: FontWeight.w400,
                    color: cs.primary.withOpacity(0.4),
                  ),
                ),
              ],
            ),
          ),
          const SizedBox(width: 12),
          Switch(
            value: value,
            onChanged: onChanged,
            activeColor: const Color(0xFFC7E5D0),
            activeTrackColor: const Color(0xFF2D8B4E),
            inactiveThumbColor: cs.primary.withOpacity(0.3),
            inactiveTrackColor: cs.primary.withOpacity(0.08),
          ),
        ],
      ),
    );
  }
}
