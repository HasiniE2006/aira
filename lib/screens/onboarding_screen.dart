import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:shared_preferences/shared_preferences.dart';

class OnboardingScreen extends StatefulWidget {
  const OnboardingScreen({super.key});

  @override
  State<OnboardingScreen> createState() => _OnboardingScreenState();
}

class _OnboardingScreenState extends State<OnboardingScreen> with WidgetsBindingObserver {
  final PageController _controller = PageController();
  int _currentPage = 0;
  static const _channel = MethodChannel('co.aira.app/reminders');

  bool _notifPermissionGranted = false;
  bool _notifGranted = false;
  bool _calendarGranted = false;
  bool _alarmGranted = false;
  bool _tileRequested = false;

  @override
  void initState() {
    super.initState();
    _controller.addListener(() {
      final page = _controller.page?.round() ?? 0;
      if (page != _currentPage) {
        // Trigger a subtle haptic on page change
        _channel.invokeMethod('triggerHaptic', {'type': 'success'});
        setState(() => _currentPage = page);
      }
    });
    WidgetsBinding.instance.addObserver(this);
    _checkPermissions();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      _checkPermissions();
    }
  }

  Future<void> _checkPermissions() async {
    try {
      final notifPerm = await _channel.invokeMethod('checkPostNotifications') ?? false;
      final notif = await _channel.invokeMethod('checkNotificationAccess') ?? false;
      final calendar = await _channel.invokeMethod('checkCalendarPermission') ?? false;
      final alarm = await _channel.invokeMethod('checkExactAlarmPermission') ?? false;
      
      if (mounted) {
        final anyNewGrant = (notifPerm && !_notifPermissionGranted) || 
                            (notif && !_notifGranted) || 
                            (calendar && !_calendarGranted) || 
                            (alarm && !_alarmGranted);

        setState(() {
          _notifPermissionGranted = notifPerm;
          _notifGranted = notif;
          _calendarGranted = calendar;
          _alarmGranted = alarm;
        });

        if (anyNewGrant) {
          _channel.invokeMethod('triggerHaptic', {'type': 'success'});
        }

        // Sync with Intelligence Features
        if (notif) {
          await _channel.invokeMethod('setNotificationIntelligence', {'enabled': true});
        }
        if (calendar) {
          await _channel.invokeMethod('setCalendarIntelligence', {'enabled': true});
        }
      }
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
      child: Scaffold(
        body: SafeArea(
          child: Column(
            children: [
              Expanded(
                child: PageView(
                  controller: _controller,
                  children: [
                    _buildScreen(
                      cs: cs,
                      tag: 'AIRA',
                      title: 'INTELLIGENT\nASSISTANCE',
                      desc: 'Bridging the gap between\nintent and action.',
                    ),
                    _buildScreen(
                      cs: cs,
                      tag: 'CAPABILITY',
                      title: 'SMART\nEXTRACTION',
                      desc: 'Share any text or URL.\nAIRA extracts the intent\nautomatically.',
                    ),
                    _buildScreen(
                      cs: cs,
                      tag: 'INTELLIGENCE',
                      title: 'PROACTIVE\nRADAR',
                      desc: 'Anticipates daily needs from\nyour calendar and messages.',
                    ),
                    _buildScreen(
                      cs: cs,
                      tag: 'CONNECTIVITY',
                      title: 'QUICK\nCAPTURE',
                      desc: 'One tap to snapshot thoughts\nfrom any app via Quick Settings.',
                      action: _OnboardingAction(
                        label: _tileRequested ? 'REQUESTED' : 'ADD TILE',
                        onTap: () async {
                          final result = await _channel.invokeMethod('requestQuickTile');
                          if (result == true) setState(() => _tileRequested = true);
                        },
                        isCompleted: _tileRequested,
                      ),
                    ),
                    _buildSetupScreen(cs),
                  ],
                ),
              ),
              _buildFooter(cs),
            ],
          ),
        ),
      ),
    );
  }

  Widget _buildScreen({
    required ColorScheme cs,
    required String tag,
    required String title,
    required String desc,
    _OnboardingAction? action,
  }) {
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 48),
      child: Column(
        mainAxisAlignment: MainAxisAlignment.center,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            tag,
            style: TextStyle(
              fontSize: 10,
              fontWeight: FontWeight.w600,
              letterSpacing: 4,
              color: cs.primary.withOpacity(0.3),
            ),
          ),
          const SizedBox(height: 16),
          Text(
            title,
            style: TextStyle(
              fontSize: 32,
              fontWeight: FontWeight.w300,
              letterSpacing: 2,
              height: 1.1,
              color: cs.primary,
            ),
          ),
          const SizedBox(height: 32),
          Text(
            desc,
            style: TextStyle(
              fontSize: 18,
              fontWeight: FontWeight.w300,
              color: cs.primary.withOpacity(0.5),
              height: 1.5,
            ),
          ),
          if (action != null) ...[
            const SizedBox(height: 48),
            _ActionButton(action: action, cs: cs),
          ],
        ],
      ),
    );
  }

  Widget _buildSetupScreen(ColorScheme cs) {
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 48),
      child: Column(
        mainAxisAlignment: MainAxisAlignment.center,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            'SETUP',
            style: TextStyle(
              fontSize: 10,
              fontWeight: FontWeight.w600,
              letterSpacing: 4,
              color: cs.primary.withOpacity(0.3),
            ),
          ),
          const SizedBox(height: 16),
          Text(
            'SYSTEM\nACCESS',
            style: TextStyle(
              fontSize: 32,
              fontWeight: FontWeight.w300,
              letterSpacing: 2,
              height: 1.1,
              color: cs.primary,
            ),
          ),
          const SizedBox(height: 40),
          _PermissionRow(
            name: 'Notifications',
            desc: 'For timely alerts',
            isGranted: _notifPermissionGranted,
            onTap: () => _channel.invokeMethod('requestPostNotifications'),
            cs: cs,
          ),
          _PermissionRow(
            name: 'Context Access',
            desc: 'For reading notifications',
            isGranted: _notifGranted,
            onTap: () => _channel.invokeMethod('requestNotificationAccess'),
            cs: cs,
          ),
          _PermissionRow(
            name: 'Calendar',
            desc: 'For Radar suggestions',
            isGranted: _calendarGranted,
            onTap: () => _channel.invokeMethod('requestCalendarPermission'),
            cs: cs,
          ),
          _PermissionRow(
            name: 'Alarms',
            desc: 'For precise delivery',
            isGranted: _alarmGranted,
            onTap: () => _channel.invokeMethod('requestExactAlarmPermission'),
            cs: cs,
          ),
          const SizedBox(height: 24),
          Text(
            'All permissions are optional.\nAIRA adapts to your choices.',
            style: TextStyle(
              fontSize: 13,
              fontWeight: FontWeight.w300,
              color: cs.primary.withOpacity(0.3),
              height: 1.5,
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildFooter(ColorScheme cs) {
    return Padding(
      padding: const EdgeInsets.fromLTRB(48, 0, 48, 48),
      child: Row(
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        children: [
          Row(
            children: List.generate(5, (index) {
              final active = index == _currentPage;
              return AnimatedContainer(
                duration: const Duration(milliseconds: 300),
                width: active ? 12 : 6,
                height: 2,
                margin: const EdgeInsets.only(right: 6),
                decoration: BoxDecoration(
                  borderRadius: BorderRadius.circular(1),
                  color: active ? cs.primary : cs.primary.withOpacity(0.1),
                ),
              );
            }),
          ),
          
          GestureDetector(
            onTap: () async {
              _channel.invokeMethod('triggerHaptic', {'type': 'success'});
              if (_currentPage < 4) {
                _controller.nextPage(
                  duration: const Duration(milliseconds: 600),
                  curve: Curves.easeInOutCubic,
                );
              } else {
                // Final explicit sync before navigation
                await _checkPermissions();
                
                final prefs = await SharedPreferences.getInstance();
                await prefs.setBool('onboarding_complete', true);
                if (mounted) {
                  Navigator.pushReplacementNamed(context, '/');
                  _channel.invokeMethod('triggerHaptic', {'type': 'completion'});
                }
              }
            },
            child: Container(
              width: 44,
              height: 44,
              decoration: BoxDecoration(
                shape: BoxShape.circle,
                border: Border.all(color: cs.primary.withOpacity(0.1)),
              ),
              child: Icon(
                _currentPage == 4 ? Icons.check : Icons.keyboard_arrow_right_rounded,
                size: 20,
                color: cs.primary,
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _OnboardingAction {
  final String label;
  final VoidCallback onTap;
  final bool isCompleted;
  _OnboardingAction({required this.label, required this.onTap, required this.isCompleted});
}

class _ActionButton extends StatelessWidget {
  final _OnboardingAction action;
  final ColorScheme cs;

  const _ActionButton({required this.action, required this.cs});

  @override
  Widget build(BuildContext context) {
    return InkWell(
      onTap: action.isCompleted ? null : action.onTap,
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 14),
        decoration: BoxDecoration(
          border: Border.all(color: cs.primary.withOpacity(0.1)),
          borderRadius: BorderRadius.circular(12),
        ),
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            Text(
              action.label,
              style: TextStyle(
                fontSize: 12,
                fontWeight: FontWeight.w600,
                letterSpacing: 1.5,
                color: action.isCompleted ? cs.primary.withOpacity(0.3) : cs.primary,
              ),
            ),
            if (action.isCompleted) ...[
              const SizedBox(width: 8),
              Icon(Icons.check, size: 14, color: Colors.green.withOpacity(0.7)),
            ],
          ],
        ),
      ),
    );
  }
}

class _PermissionRow extends StatelessWidget {
  final String name;
  final String desc;
  final bool isGranted;
  final VoidCallback onTap;
  final ColorScheme cs;

  const _PermissionRow({
    required this.name,
    required this.desc,
    required this.isGranted,
    required this.onTap,
    required this.cs,
  });

  @override
  Widget build(BuildContext context) {
    return InkWell(
      onTap: isGranted ? null : onTap,
      child: Container(
        padding: const EdgeInsets.symmetric(vertical: 16),
        decoration: BoxDecoration(
          border: Border(bottom: BorderSide(color: cs.primary.withOpacity(0.04))),
        ),
        child: Row(
          children: [
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    name,
                    style: TextStyle(
                      fontSize: 16,
                      fontWeight: FontWeight.w400,
                      color: isGranted ? cs.primary.withOpacity(0.4) : cs.primary,
                    ),
                  ),
                  Text(
                    desc,
                    style: TextStyle(
                      fontSize: 12,
                      fontWeight: FontWeight.w300,
                      color: cs.primary.withOpacity(0.3),
                    ),
                  ),
                ],
              ),
            ),
            if (isGranted)
              Icon(Icons.check_circle_outline_rounded, size: 18, color: Colors.green.withOpacity(0.6))
            else
              Text(
                'GRANT',
                style: TextStyle(
                  fontSize: 10,
                  fontWeight: FontWeight.w600,
                  letterSpacing: 1,
                  color: cs.primary.withOpacity(0.4),
                ),
              ),
          ],
        ),
      ),
    );
  }
}
