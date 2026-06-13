import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'screens/settings_screen.dart';
import 'screens/onboarding_screen.dart';
import 'package:shared_preferences/shared_preferences.dart';

void main() async {
  WidgetsFlutterBinding.ensureInitialized();
  SystemChrome.setEnabledSystemUIMode(SystemUiMode.edgeToEdge);
  
  final prefs = await SharedPreferences.getInstance();
  final onboardingComplete = prefs.getBool('onboarding_complete') ?? false;
  
  runApp(AiraApp(onboardingComplete: onboardingComplete));
}

// ─────────────────────────────────────────────────────────────────────────────
// App Root
// ─────────────────────────────────────────────────────────────────────────────

class AiraApp extends StatelessWidget {
  final bool onboardingComplete;
  const AiraApp({super.key, required this.onboardingComplete});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      debugShowCheckedModeBanner: false,
      title: 'AIRA',
      themeMode: ThemeMode.system,
      theme: ThemeData(
        brightness: Brightness.light,
        scaffoldBackgroundColor: const Color(0xFFFAFAFA),
        colorScheme: const ColorScheme.light(
          primary: Color(0xFF1A1A1A),
          secondary: Color(0xFF9E9E9E),
          surface: Colors.white,
        ),
        appBarTheme: const AppBarTheme(
          elevation: 0,
          scrolledUnderElevation: 0,
          backgroundColor: Color(0xFFFAFAFA),
          foregroundColor: Color(0xFF1A1A1A),
          systemOverlayStyle: SystemUiOverlayStyle(
            statusBarColor: Colors.transparent,
            statusBarIconBrightness: Brightness.dark,
            systemNavigationBarColor: Colors.transparent,
            systemNavigationBarIconBrightness: Brightness.dark,
            systemNavigationBarContrastEnforced: false,
          ),
        ),
      ),
      darkTheme: ThemeData(
        brightness: Brightness.dark,
        scaffoldBackgroundColor: const Color(0xFF0D0D0D),
        colorScheme: const ColorScheme.dark(
          primary: Color(0xFFE8E8E8),
          secondary: Color(0xFF6B6B6B),
          surface: Color(0xFF161616),
        ),
        appBarTheme: const AppBarTheme(
          elevation: 0,
          scrolledUnderElevation: 0,
          backgroundColor: Color(0xFF0D0D0D),
          foregroundColor: Color(0xFFE8E8E8),
          systemOverlayStyle: SystemUiOverlayStyle(
            statusBarColor: Colors.transparent,
            statusBarIconBrightness: Brightness.light,
            systemNavigationBarColor: Colors.transparent,
            systemNavigationBarIconBrightness: Brightness.light,
            systemNavigationBarContrastEnforced: false,
          ),
        ),
      ),
      initialRoute: onboardingComplete ? '/' : '/onboarding',
      routes: {
        '/': (context) => const ReminderListScreen(),
        '/settings': (context) => const SettingsScreen(),
        '/onboarding': (context) => const OnboardingScreen(),
      },
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Main Screen — Reminder List
// ─────────────────────────────────────────────────────────────────────────────

class ReminderListScreen extends StatefulWidget {
  const ReminderListScreen({super.key});

  @override
  State<ReminderListScreen> createState() => _ReminderListScreenState();
}

class _ReminderListScreenState extends State<ReminderListScreen>
    with WidgetsBindingObserver {
  static const _channel = MethodChannel('co.aira.app/reminders');
  static const _eventChannel = EventChannel('co.aira.app/share_event');

  List<Map<dynamic, dynamic>> _pending = [];
  List<Map<dynamic, dynamic>> _done = [];
  List<Map<dynamic, dynamic>> _shadows = [];
  String _filter = 'all'; // 'all' or 'radar'
  bool _doneExpanded = false;
  bool _radarEnabled = true;
  int? _editingId;

  bool _keyboardWasVisible = false;

  @override
  void didChangeMetrics() {
    super.didChangeMetrics();
    final bottomInset = WidgetsBinding.instance.platformDispatcher.views.first.viewInsets.bottom;

    if (_editingId == null) {
      _keyboardWasVisible = false;
      return;
    }

    if (bottomInset > 0) {
      _keyboardWasVisible = true;
    } else if (_editingId != null && _keyboardWasVisible && bottomInset == 0) {
      // Keyboard was visible and is now hidden (user hit back)
      setState(() {
        _editingId = null;
        _keyboardWasVisible = false;
      });
    }
  }

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _fetchReminders();
    try {
      _channel.invokeMethod('preDownloadModel');
    } on PlatformException catch (e) {
      debugPrint("AIRA: Failed to trigger pre-download: ${e.message}");
    }
    _eventChannel.receiveBroadcastStream().listen((event) {
      if (event == 'updated') _fetchReminders();
    }, onError: (e) {
      debugPrint("AIRA: Event stream error: $e");
    });
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) _fetchReminders();
  }


  Future<void> _fetchReminders() async {
    try {
      final List<dynamic>? items = await _channel.invokeMethod('getReminders');
      if (items == null) return;
      
      final List<Map<String, dynamic>> all =
          List<Map<String, dynamic>>.from(items.map((e) => Map<String, dynamic>.from(e)));

      if (mounted) {
        setState(() {
          final List<Map<String, dynamic>> pendingItems =
              all.where((r) => r['status'] != 'done' && r['status'] != 'DONE').toList();

          final Map<int, Map<String, dynamic>> parentMap = {};
          final List<Map<String, dynamic>> childList = [];

          for (final r in pendingItems) {
            final pid = (r['parent_id'] as num?)?.toInt() ?? -1;
            if (pid == -1) {
              parentMap[r['id'] as int] = r;
            } else {
              childList.add(r);
            }
          }

          for (final child in childList) {
            final pid = (child['parent_id'] as num).toInt();
            if (parentMap.containsKey(pid)) {
              parentMap[pid]!['warning'] = child;
            } else {
              parentMap[child['id'] as int] = child;
            }
          }

          _pending = parentMap.values.where((r) => (r['parent_id'] as num?)?.toInt() == -1).toList();
          _pending.sort((a, b) {
            final at = a['reminder_time'] as int? ?? 0;
            final bt = b['reminder_time'] as int? ?? 0;
            if (at == 0 && bt != 0) return 1;
            if (bt == 0 && at != 0) return -1;
            return at.compareTo(bt);
          });

          _done = all.where((r) => r['status'] == 'done' || r['status'] == 'DONE').toList();
          _done.sort((a, b) {
            final at = a['reminder_time'] as int? ?? 0;
            final bt = b['reminder_time'] as int? ?? 0;
            return bt.compareTo(at);
          });
        });
      }
    } catch (_) {}
    _fetchRadarStatus();
    _fetchShadows();
  }

  Future<void> _fetchRadarStatus() async {
    try {
      final enabled = await _channel.invokeMethod('getCalendarIntelligence');
      if (mounted) {
        setState(() {
          _radarEnabled = enabled as bool? ?? false;
        });
      }
    } catch (_) {}
  }

  Future<void> _fetchShadows() async {
    try {
      final List<dynamic>? items = await _channel.invokeMethod('getRadarSuggestions');
      if (items == null) return;
      if (mounted) {
        setState(() {
          _shadows = List<Map<String, dynamic>>.from(
            items.map((e) => Map<String, dynamic>.from(e)),
          );
          // Auto-exit Radar view if empty
          if (_shadows.isEmpty && _filter == 'radar') {
            _filter = 'all';
          }
        });
      }
    } catch (_) {}
  }

  void _markDone(int id, int index) {
    final item = _pending[index];
    final recurrence = item['recurrence_rule'] as String?;
    final isRecurring = recurrence != null && recurrence.isNotEmpty;
    setState(() {
      _pending.removeAt(index);
      if (!isRecurring) _done.insert(0, item);
    });
    _channel.invokeMethod('markDone', {'id': id}).then((_) {
      _fetchReminders();
    });
  }

  void _acceptRadar(int id) {
    _channel.invokeMethod('acceptRadarSuggestion', {'id': id}).then((_) {
      _fetchReminders();
    });
  }

  void _ignoreRadar(int id) {
    _channel.invokeMethod('ignoreRadarSuggestion', {'id': id}).then((_) {
      _fetchShadows();
    });
  }

  void _delete(int id, int index, bool isPending) {
    setState(() {
      if (isPending) {
        _pending.removeAt(index);
      } else {
        _done.removeAt(index);
      }
    });
    _channel.invokeMethod('deleteReminder', {'id': id});
  }

  // ── Formatting helpers ──

  String _timeLabel(int ms) {
    final d = DateTime.fromMillisecondsSinceEpoch(ms);
    final h = d.hour;
    final m = d.minute;
    final period = h >= 12 ? 'PM' : 'AM';
    final h12 = h == 0 ? 12 : (h > 12 ? h - 12 : h);
    return '$h12:${m.toString().padLeft(2, '0')} $period';
  }

  String _dateLabel(int ms) {
    final d = DateTime.fromMillisecondsSinceEpoch(ms);
    final now = DateTime.now();
    final today = DateTime(now.year, now.month, now.day);
    final target = DateTime(d.year, d.month, d.day);
    final diff = target.difference(today).inDays;

    if (diff == 0) return 'Today';
    if (diff == 1) return 'Tomorrow';
    if (diff == -1) return 'Yesterday';
    if (diff > 1 && diff < 7) {
      const days = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];
      return days[d.weekday - 1];
    }
    return '${d.day}/${d.month}';
  }

  String _relativeLabel(int ms) {
    final diff = DateTime.fromMillisecondsSinceEpoch(
      ms,
    ).difference(DateTime.now());
    if (diff.isNegative) return 'overdue';
    if (diff.inDays > 0) return 'in ${diff.inDays}d';
    if (diff.inHours > 0) return 'in ${diff.inHours}h ${diff.inMinutes % 60}m';
    if (diff.inMinutes > 0) return 'in ${diff.inMinutes}m';
    return 'now';
  }

  // ── Build ──

  @override
  Widget build(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    final dim = cs.primary.withOpacity(0.4);
    final brightness = Theme.of(context).brightness;
    final isDark = brightness == Brightness.dark;

    return AnnotatedRegion<SystemUiOverlayStyle>(
      value: SystemUiOverlayStyle(
        statusBarColor: Colors.transparent,
        statusBarIconBrightness: isDark ? Brightness.light : Brightness.dark,
        systemNavigationBarColor: Colors.transparent,
        systemNavigationBarIconBrightness: isDark ? Brightness.light : Brightness.dark,
        systemNavigationBarContrastEnforced: false,
      ),
      child: PopScope(
        canPop: _editingId == null,
        onPopInvokedWithResult: (didPop, result) {
          if (!didPop && _editingId != null) {
            setState(() => _editingId = null);
          }
        },
        child: Scaffold(
      body: SafeArea(
        child: Column(
          children: [
            // ── Fixed Header ──
            Padding(
              padding: const EdgeInsets.fromLTRB(24, 32, 24, 24),
              child: Row(
                crossAxisAlignment: CrossAxisAlignment.center,
                children: [
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          'AIRA',
                          style: TextStyle(
                            fontSize: 28,
                            fontWeight: FontWeight.w300,
                            letterSpacing: 6,
                            color: cs.primary,
                          ),
                        ),
                        const SizedBox(height: 2),
                        Text(
                          _pending.isEmpty
                              ? 'No reminders'
                              : '${_pending.length} pending',
                          style: TextStyle(
                            fontSize: 13,
                            fontWeight: FontWeight.w400,
                            color: dim,
                            letterSpacing: 0.5,
                          ),
                        ),
                      ],
                    ),
                  ),

                  GestureDetector(
                    onTap: () async {
                      final changed = await Navigator.push<bool>(
                        context,
                        MaterialPageRoute(
                          builder: (_) => const SettingsScreen(),
                        ),
                      );
                      if (changed == true) _fetchReminders();
                    },
                    child: Container(
                      width: 40,
                      height: 40,
                      decoration: BoxDecoration(
                        shape: BoxShape.circle,
                        border: Border.all(color: cs.primary.withOpacity(0.1)),
                      ),
                      child: Icon(Icons.tune, size: 18, color: dim),
                    ),
                  ),
                ],
              ),
            ),
            // ── Filter Chips (v18.8 Design Alignment) ──
            if (_radarEnabled && _shadows.isNotEmpty)
              Padding(
                padding: const EdgeInsets.fromLTRB(28, 0, 24, 20),
                child: Row(
                  children: [
                    _AiraChip(
                      label: 'ALL',
                      isSelected: _filter == 'all',
                      onTap: () => setState(() => _filter = 'all'),
                    ),
                    const SizedBox(width: 16),
                    _AiraChip(
                      label: 'RADAR',
                      isSelected: _filter == 'radar',
                      icon: Icons.auto_awesome_rounded,
                      onTap: () => setState(() => _filter = 'radar'),
                    ),
                  ],
                ),
              ),

            // ── Scrollable content ──
            Expanded(
              child: RefreshIndicator(
                color: cs.primary,
                onRefresh: _fetchReminders,
                child: CustomScrollView(
                  physics: const AlwaysScrollableScrollPhysics(),
                  slivers: [
                    // ── Radar Section (Predictions) ──
                    if (_radarEnabled && _shadows.isNotEmpty && _filter == 'radar')
                      SliverPadding(
                        padding: const EdgeInsets.fromLTRB(24, 0, 24, 20),
                        sliver: SliverToBoxAdapter(
                          child: _RadarSection(
                            items: _shadows,
                            onAccept: _acceptRadar,
                            onIgnore: _ignoreRadar,
                          ),
                        ),
                      ),
                    
                    // ── Radar Empty State (Clear Skies) ──
                    if (_radarEnabled && _shadows.isEmpty && _filter == 'radar')
                      SliverFillRemaining(
                        hasScrollBody: false,
                        child: Center(
                          child: Column(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              Icon(
                                Icons.auto_awesome_rounded,
                                size: 48,
                                color: cs.primary.withOpacity(0.08),
                              ),
                              const SizedBox(height: 16),
                              Text(
                                'Radar is clear',
                                style: TextStyle(
                                  fontSize: 16,
                                  fontWeight: FontWeight.w300,
                                  color: dim,
                                  letterSpacing: 1,
                                ),
                              ),
                              const SizedBox(height: 6),
                              Text(
                                "We'll nudge you when something pops up",
                                style: TextStyle(
                                  fontSize: 12,
                                  color: cs.primary.withOpacity(0.2),
                                ),
                              ),
                            ],
                          ),
                        ),
                      ),

                    // ── Empty state (Main List) ──
                    if (_filter == 'all' && _pending.isEmpty && _done.isEmpty)
                      SliverFillRemaining(
                        hasScrollBody: false,
                        child: Center(
                          child: Column(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              Icon(
                                Icons.notifications_none_rounded,
                                size: 48,
                                color: cs.primary.withOpacity(0.12),
                              ),
                              const SizedBox(height: 16),
                              Text(
                                'All clear',
                                style: TextStyle(
                                  fontSize: 16,
                                  fontWeight: FontWeight.w300,
                                  color: dim,
                                  letterSpacing: 1,
                                ),
                              ),
                              const SizedBox(height: 6),
                              Text(
                                'Share text to AIRA to create reminders',
                                style: TextStyle(
                                  fontSize: 12,
                                  color: cs.primary.withOpacity(0.25),
                                ),
                              ),
                            ],
                          ),
                        ),
                      ),

                    // ── Pending reminders ──
                    if (_filter == 'all' && _pending.isNotEmpty)
                      SliverPadding(
                        padding: const EdgeInsets.symmetric(horizontal: 24),
                        sliver: SliverList(
                          delegate: SliverChildBuilderDelegate((
                            context,
                            index,
                          ) {
                            final item = _pending[index];
                            final id = item['id'] as int;
                            // Reverted: Use raw content as primary header
                            final content = item['content'] as String? ?? '';
                            final recurrence = item['recurrence_rule'] as String? ?? '';
                            final ts = item['reminder_time'] as int?;
                            final hasTime = ts != null && ts > 0;

                            return Dismissible(
                              key: ValueKey('p_$id'),
                              background: Container(
                                alignment: Alignment.centerLeft,
                                padding: const EdgeInsets.only(left: 20),
                                decoration: BoxDecoration(
                                  color: const Color(
                                    0xFF2D8B4E,
                                  ).withOpacity(0.12),
                                  borderRadius: BorderRadius.circular(8),
                                ),
                                child: Icon(
                                  Icons.check_rounded,
                                  color: const Color(
                                    0xFF2D8B4E,
                                  ).withOpacity(0.7),
                                  size: 22,
                                ),
                              ),
                              secondaryBackground: Container(
                                alignment: Alignment.centerRight,
                                padding: const EdgeInsets.only(right: 20),
                                decoration: BoxDecoration(
                                  color: const Color(
                                    0xFFB33A3A,
                                  ).withOpacity(0.12),
                                  borderRadius: BorderRadius.circular(8),
                                ),
                                child: Icon(
                                  Icons.close_rounded,
                                  color: const Color(
                                    0xFFB33A3A,
                                  ).withOpacity(0.7),
                                  size: 22,
                                ),
                              ),
                              onDismissed: (dir) {
                                if (dir == DismissDirection.startToEnd) {
                                  _markDone(id, index);
                                } else {
                                  _delete(id, index, true);
                                }
                              },
                              child: _ReminderRow(
                                id: id,
                                content: content,
                                recurrenceRule: recurrence,
                                timeLabel: hasTime ? _timeLabel(ts) : null,
                                dateLabel: hasTime ? _dateLabel(ts) : null,
                                relativeLabel: hasTime ? _relativeLabel(ts) : null,
                                isProcessing: !hasTime,
                                isEditing: _editingId == id,
                                warning: item['warning'] as Map<String, dynamic>?,
                                onEditStart: () {
                                  _channel.invokeMethod('triggerHaptic', {'type': 'success'});
                                  setState(() => _editingId = id);
                                },
                                onEditCancel: () => setState(() => _editingId = null),
                                onUpdate: (newText) {
                                  _channel.invokeMethod('updateReminder', {
                                    'id': id,
                                    'text': newText,
                                  }).then((_) {
                                    setState(() => _editingId = null);
                                    _fetchReminders();
                                  });
                                },
                              ),
                            );
                          }, childCount: _pending.length),
                        ),
                      ),

                    // ── Completed section ──
                    if (_filter == 'all' && _done.isNotEmpty) ...[
                      SliverPadding(
                        padding: const EdgeInsets.fromLTRB(24, 32, 24, 12),
                        sliver: SliverToBoxAdapter(
                          child: GestureDetector(
                            onTap: () =>
                                setState(() => _doneExpanded = !_doneExpanded),
                            behavior: HitTestBehavior.opaque,
                            child: Row(
                              children: [
                                Text(
                                  'COMPLETED',
                                  style: TextStyle(
                                    fontSize: 11,
                                    fontWeight: FontWeight.w500,
                                    letterSpacing: 2,
                                    color: cs.primary.withOpacity(0.2),
                                  ),
                                ),
                                const SizedBox(width: 6),
                                Text(
                                  '${_done.length}',
                                  style: TextStyle(
                                    fontSize: 11,
                                    fontWeight: FontWeight.w400,
                                    color: cs.primary.withOpacity(0.15),
                                  ),
                                ),
                                const Spacer(),
                                Icon(
                                  _doneExpanded
                                      ? Icons.keyboard_arrow_up_rounded
                                      : Icons.keyboard_arrow_down_rounded,
                                  size: 18,
                                  color: cs.primary.withOpacity(0.2),
                                ),
                              ],
                            ),
                          ),
                        ),
                      ),
                      if (_doneExpanded)
                        SliverPadding(
                          padding: const EdgeInsets.symmetric(horizontal: 24),
                          sliver: SliverList(
                            delegate: SliverChildBuilderDelegate((
                              context,
                              index,
                            ) {
                              final item = _done[index];
                              final id = item['id'] as int;
                              final content = item['content'] as String? ?? '';

                              return Dismissible(
                                key: ValueKey('d_$id'),
                                direction: DismissDirection.endToStart,
                                background: Container(
                                  alignment: Alignment.centerRight,
                                  padding: const EdgeInsets.only(right: 20),
                                  decoration: BoxDecoration(
                                    color: const Color(
                                      0xFFB33A3A,
                                    ).withOpacity(0.12),
                                    borderRadius: BorderRadius.circular(8),
                                  ),
                                  child: Icon(
                                    Icons.close_rounded,
                                    color: const Color(
                                      0xFFB33A3A,
                                    ).withOpacity(0.7),
                                    size: 22,
                                  ),
                                ),
                                onDismissed: (_) => _delete(id, index, false),
                                child: _CompletedRow(content: content),
                              );
                            }, childCount: _done.length),
                          ),
                        ),
                    ],

                    // Bottom breathing space
                    const SliverPadding(padding: EdgeInsets.only(bottom: 80)),
                  ],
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

// ─────────────────────────────────────────────────────────────────────────────
// Reminder Row Widget
// ─────────────────────────────────────────────────────────────────────────────

class _ReminderRow extends StatefulWidget {
  final int id;
  final String content;
  final String? recurrenceRule;
  final String? timeLabel;
  final String? dateLabel;
  final String? relativeLabel;
  final bool isProcessing;
  final bool isEditing;
  final Map<String, dynamic>? warning;
  final Function(String) onUpdate;
  final VoidCallback onEditStart;
  final VoidCallback onEditCancel;

  const _ReminderRow({
    required this.id,
    required this.content,
    required this.onUpdate,
    required this.onEditStart,
    required this.onEditCancel,
    this.recurrenceRule,
    this.timeLabel,
    this.dateLabel,
    this.relativeLabel,
    this.isProcessing = false,
    this.isEditing = false,
    this.warning,
  });

  @override
  State<_ReminderRow> createState() => _ReminderRowState();
}

class _ReminderRowState extends State<_ReminderRow> {
  late TextEditingController _controller;
  late FocusNode _focusNode;

  @override
  void initState() {
    super.initState();
    _controller = TextEditingController(text: widget.content);
    _focusNode = FocusNode();
  }

  @override
  void didUpdateWidget(_ReminderRow oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (widget.isEditing && !oldWidget.isEditing) {
      // Just entered edit mode
      _controller.text = widget.content;
      _controller.selection = TextSelection.fromPosition(
        TextPosition(offset: _controller.text.length),
      );
      _focusNode.requestFocus();
    } else if (!widget.isEditing && oldWidget.isEditing) {
      // Just exited edit mode
      _focusNode.unfocus();
    }
  }

  @override
  void dispose() {
    _controller.dispose();
    _focusNode.dispose();
    super.dispose();
  }

  void _submit() {
    if (_controller.text.trim().isNotEmpty && _controller.text != widget.content) {
      widget.onUpdate(_controller.text.trim());
    } else {
      widget.onEditCancel();
    }
  }

  @override
  Widget build(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    final dim = cs.primary.withOpacity(0.35);
    final isOverdue = widget.relativeLabel == 'overdue';

    return GestureDetector(
      onLongPress: widget.onEditStart,
      child: Padding(
        padding: const EdgeInsets.only(bottom: 2),
        child: Container(
          padding: const EdgeInsets.symmetric(vertical: 16, horizontal: 4),
          decoration: BoxDecoration(
            border: Border(
              bottom: BorderSide(color: cs.primary.withOpacity(0.04)),
            ),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              // Content text or TextField
              AnimatedSwitcher(
                duration: const Duration(milliseconds: 120),
                layoutBuilder: (child, children) => Stack(
                  alignment: Alignment.centerLeft,
                  children: [if (child != null) child, ...children],
                ),
                child: widget.isEditing
                    ? TextField(
                        key: const ValueKey('editing'),
                        controller: _controller,
                        focusNode: _focusNode,
                        autofocus: true,
                        cursorColor: cs.primary.withOpacity(0.5),
                        cursorWidth: 1.5,
                        cursorHeight: 18,
                        style: TextStyle(
                          fontSize: 15,
                          fontWeight: FontWeight.w400,
                          color: cs.primary,
                          height: 1.4,
                        ),
                        decoration: const InputDecoration(
                          isDense: true,
                          isCollapsed: true,
                          contentPadding: EdgeInsets.zero,
                          border: InputBorder.none,
                          focusedBorder: InputBorder.none,
                          enabledBorder: InputBorder.none,
                        ),
                        onSubmitted: (_) => _submit(),
                        onTapOutside: (_) => widget.onEditCancel(),
                      )
                    : Text(
                        widget.content,
                        key: const ValueKey('static'),
                        style: TextStyle(
                          fontSize: 15,
                          fontWeight: FontWeight.w400,
                          color: cs.primary,
                          height: 1.4,
                        ),
                      ),
              ),

              if (widget.isProcessing) ...[
                const SizedBox(height: 6),
                Text(
                  'Scheduling…',
                  style: TextStyle(
                    fontSize: 12,
                    fontWeight: FontWeight.w400,
                    color: cs.primary.withOpacity(0.2),
                    fontStyle: FontStyle.italic,
                  ),
                ),
              ] else if (widget.timeLabel != null && !widget.isEditing) ...[
                const SizedBox(height: 8),
                Row(
                  children: [
                    Text(
                      '${widget.dateLabel}  ·  ${widget.timeLabel}',
                      style: TextStyle(
                        fontSize: 12,
                        fontWeight: FontWeight.w400,
                        color: dim,
                        letterSpacing: 0.3,
                      ),
                    ),
                    if (widget.recurrenceRule != null && widget.recurrenceRule!.isNotEmpty) ...[
                      const SizedBox(width: 8),
                      Icon(
                        Icons.repeat_rounded,
                        size: 13,
                        color: dim.withOpacity(0.5),
                      ),
                    ],
                    const SizedBox(width: 8),
                    Container(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 6,
                        vertical: 2,
                      ),
                      decoration: BoxDecoration(
                        color: isOverdue ? const Color(0xFFB33A3A).withOpacity(0.08) : cs.primary.withOpacity(0.04),
                        borderRadius: BorderRadius.circular(4),
                      ),
                      child: Text(
                        widget.relativeLabel!,
                        style: TextStyle(
                          fontSize: 11,
                          fontWeight: FontWeight.w500,
                          color: isOverdue ? const Color(0xFFB33A3A).withOpacity(0.7) : cs.primary.withOpacity(0.3),
                        ),
                      ),
                    ),
                  ],
                ),
              ],

              // ── Nested Warning Banner ──
              if (widget.warning != null && !widget.isEditing) ...[
                const SizedBox(height: 12),
                Container(
                  width: double.infinity,
                  padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 8),
                  decoration: BoxDecoration(
                    color: cs.primary.withOpacity(0.035),
                    borderRadius: BorderRadius.circular(6),
                  ),
                  child: Row(
                    children: [
                      Icon(
                        Icons.tips_and_updates_outlined,
                        size: 14,
                        color: cs.primary.withOpacity(0.4),
                      ),
                      const SizedBox(width: 8),
                      Expanded(
                        child: Text(
                          'Early Warning',
                          style: TextStyle(
                            fontSize: 12,
                            fontWeight: FontWeight.w400,
                            color: cs.primary.withOpacity(0.5),
                            letterSpacing: 0.2,
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Intelligence Radar Widgets
// ─────────────────────────────────────────────────────────────────────────────

class _RadarSection extends StatelessWidget {
  final List<Map<dynamic, dynamic>> items;
  final Function(int id) onAccept;
  final Function(int id) onIgnore;

  const _RadarSection({
    required this.items,
    required this.onAccept,
    required this.onIgnore,
  });

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        ...items.map((item) {
          return _RadarItem(
            item: item,
            onAccept: () => onAccept(item['id'] as int),
            onIgnore: () => onIgnore(item['id'] as int),
          );
        }),
      ],
    );
  }
}

class _RadarItem extends StatelessWidget {
  final Map<dynamic, dynamic> item;
  final VoidCallback onAccept;
  final VoidCallback onIgnore;

  const _RadarItem({
    required this.item,
    required this.onAccept,
    required this.onIgnore,
  });

  @override
  Widget build(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    final content = item['content'] as String? ?? '';
    final timeMs = item['reminder_time'] as int? ?? 0;
    final type = item['radar_type'] as String? ?? 'meeting';
    
    final timeStr = TimeOfDay.fromDateTime(
      DateTime.fromMillisecondsSinceEpoch(timeMs),
    ).format(context);

    // Intent-specific icons
    final IconData iconData;
    final Color iconColor;
    
    switch (type) {
      case 'travel':
        iconData = Icons.directions_car_rounded;
        iconColor = const Color(0xFF5B89FF);
        break;
      case 'connect':
        iconData = Icons.videocam_rounded;
        iconColor = const Color(0xFF2D8B4E);
        break;
      case 'prep':
        iconData = Icons.assignment_rounded;
        iconColor = const Color(0xFFFFB74D);
        break;
      default:
        iconData = Icons.event_rounded;
        iconColor = cs.primary.withOpacity(0.4);
    }

    return Container(
      margin: const EdgeInsets.only(bottom: 8),
      padding: const EdgeInsets.fromLTRB(14, 12, 12, 12),
      decoration: BoxDecoration(
        color: cs.primary.withOpacity(0.04),
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: cs.primary.withOpacity(0.03)),
      ),
      child: Row(
        children: [
          Icon(iconData, size: 18, color: iconColor.withOpacity(0.7)),
          const SizedBox(width: 14),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  content,
                  style: TextStyle(
                    fontSize: 13,
                    fontWeight: FontWeight.w400,
                    color: cs.primary.withOpacity(0.8),
                    height: 1.3,
                  ),
                ),
                Text(
                  '$type nudge for $timeStr',
                  style: TextStyle(
                    fontSize: 10,
                    color: cs.primary.withOpacity(0.3),
                    letterSpacing: 0.2,
                  ),
                ),
              ],
            ),
          ),
          const SizedBox(width: 8),
          // Actions
          IconButton(
            icon: Icon(Icons.close_rounded, size: 20, color: cs.primary.withOpacity(0.2)),
            onPressed: onIgnore,
            splashRadius: 20,
            constraints: const BoxConstraints(),
            padding: const EdgeInsets.all(4),
          ),
          const SizedBox(width: 4),
          IconButton(
            icon: const Icon(Icons.check_rounded, size: 20, color: Color(0xFF2D8B4E)),
            onPressed: onAccept,
            splashRadius: 20,
            constraints: const BoxConstraints(),
            padding: const EdgeInsets.all(4),
          ),
        ],
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Completed Row Widget
// ─────────────────────────────────────────────────────────────────────────────

class _CompletedRow extends StatelessWidget {
  final String content;

  const _CompletedRow({required this.content});

  @override
  Widget build(BuildContext context) {
    final cs = Theme.of(context).colorScheme;

    return Padding(
      padding: const EdgeInsets.only(bottom: 2),
      child: Container(
        padding: const EdgeInsets.symmetric(vertical: 12, horizontal: 4),
        decoration: BoxDecoration(
          border: Border(
            bottom: BorderSide(color: cs.primary.withOpacity(0.03)),
          ),
        ),
        child: Text(
          content,
          style: TextStyle(
            fontSize: 14,
            fontWeight: FontWeight.w300,
            color: cs.primary.withOpacity(0.2),
            decoration: TextDecoration.lineThrough,
            decorationColor: cs.primary.withOpacity(0.12),
            height: 1.4,
          ),
        ),
      ),
    );
  }
}

class _AiraChip extends StatelessWidget {
  final String label;
  final bool isSelected;
  final IconData? icon;
  final VoidCallback onTap;

  const _AiraChip({
    required this.label,
    required this.isSelected,
    this.icon,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    
    return GestureDetector(
      onTap: onTap,
      behavior: HitTestBehavior.opaque,
      child: AnimatedContainer(
        duration: const Duration(milliseconds: 200),
        curve: Curves.easeInOut,
        padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
        decoration: BoxDecoration(
          color: isSelected ? cs.primary.withOpacity(0.08) : Colors.transparent,
          borderRadius: BorderRadius.circular(20),
          border: Border.all(
            color: isSelected 
                ? cs.primary.withOpacity(0.12)
                : cs.primary.withOpacity(0.05),
          ),
        ),
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            if (icon != null) ...[
              Icon(
                icon,
                size: 14,
                color: isSelected 
                    ? cs.primary.withOpacity(0.8)
                    : cs.primary.withOpacity(0.2),
              ),
              const SizedBox(width: 8),
            ],
            Text(
              label,
              style: TextStyle(
                fontSize: 10,
                fontWeight: isSelected ? FontWeight.w600 : FontWeight.w500,
                letterSpacing: 2.0,
                color: isSelected 
                    ? cs.primary.withOpacity(0.85)
                    : cs.primary.withOpacity(0.25),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

