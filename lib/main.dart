import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

const _phoneIntentChannel = MethodChannel(
  'com.example.puente_whatsapp/phone_intents',
);

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  runApp(const PuenteApp());
}

class PuenteApp extends StatelessWidget {
  const PuenteApp({super.key});

  @override
  Widget build(BuildContext context) => MaterialApp(
    title: 'Puente a WhatsApp',
    debugShowCheckedModeBanner: false,
    theme: ThemeData(
      colorScheme: ColorScheme.fromSeed(seedColor: const Color(0xFF008069)),
      useMaterial3: true,
    ),
    home: const PhoneIntentPage(),
  );
}

/// Normalizes Bolivian and international phone numbers to E.164 (+digits).
String? normalizePhone(String? raw) {
  if (raw == null || raw.length > 256) return null;
  var value = raw.trim();
  if (value.startsWith('tel:')) value = value.substring(4);
  if (value.isEmpty || value.contains('#') || value.contains('*')) return null;
  if (!RegExp(r'^\+?[0-9 ()\-.]+$').hasMatch(value)) return null;
  value = value.replaceAll(RegExp(r'[ ()\-.]'), '');
  if (value.startsWith('00')) value = '+${value.substring(2)}';
  if (RegExp(r'^[67]\d{7}$').hasMatch(value)) return '+591$value';
  final explicitCountry = value.startsWith('+') || value.startsWith('591');
  if (!explicitCountry) return null;
  final digits = value.startsWith('+') ? value.substring(1) : value;
  if (!RegExp(r'^[1-9]\d{7,14}$').hasMatch(digits)) return null;
  if (digits.startsWith('591') &&
      !RegExp(r'^591[2-7]\d{7}$').hasMatch(digits)) {
    return null;
  }
  return '+$digits';
}

class BridgeStatus {
  const BridgeStatus({
    required this.bridgeEnabled,
    required this.autoOpenDial,
    required this.roleSupported,
    required this.roleAvailable,
    required this.roleHeld,
    this.overlayAllowed = false,
    this.notificationsEnabled = false,
    this.isXiaomi = false,
    this.handoffPending = false,
    this.lastError,
    this.lastNumber,
    this.lastSource,
    this.flowTestRoute,
  });

  factory BridgeStatus.fromMap(Map<dynamic, dynamic>? map) {
    if (map == null) {
      return const BridgeStatus(
        bridgeEnabled: true,
        autoOpenDial: true,
        roleSupported: false,
        roleAvailable: false,
        roleHeld: false,
      );
    }
    return BridgeStatus(
      bridgeEnabled: map['bridgeEnabled'] as bool? ?? true,
      autoOpenDial: map['autoOpenDial'] as bool? ?? true,
      roleSupported: map['roleSupported'] as bool? ?? false,
      roleAvailable: map['roleAvailable'] as bool? ?? false,
      roleHeld: map['roleHeld'] as bool? ?? false,
      overlayAllowed: map['overlayAllowed'] as bool? ?? false,
      notificationsEnabled: map['notificationsEnabled'] as bool? ?? false,
      isXiaomi: map['isXiaomi'] as bool? ?? false,
      handoffPending: map['handoffPending'] as bool? ?? false,
      lastError: map['lastError'] as String?,
      lastNumber: map['lastNumber'] as String?,
      lastSource: map['lastSource'] as String?,
      flowTestRoute: map['flowTestRoute'] as String?,
    );
  }

  final bool bridgeEnabled;
  final bool autoOpenDial;
  final bool roleSupported;
  final bool roleAvailable;
  final bool roleHeld;
  final bool overlayAllowed;
  final bool notificationsEnabled;
  final bool isXiaomi;
  final bool handoffPending;
  final String? lastError;
  final String? lastNumber;
  final String? lastSource;
  final String? flowTestRoute;
}

class PhoneIntentPage extends StatefulWidget {
  const PhoneIntentPage({super.key});

  @override
  State<PhoneIntentPage> createState() => _PhoneIntentPageState();
}

class _PhoneIntentPageState extends State<PhoneIntentPage> {
  final TextEditingController _manualController = TextEditingController();

  BridgeStatus _status = const BridgeStatus(
    bridgeEnabled: true,
    autoOpenDial: true,
    roleSupported: false,
    roleAvailable: false,
    roleHeld: false,
  );
  String? _number;
  String? _intentAction;
  String? _error;
  int? _lastEventId;
  bool _openingWhatsApp = false;
  bool _loadingStatus = true;

  @override
  void initState() {
    super.initState();
    _phoneIntentChannel.setMethodCallHandler(_onNativeCall);
    _loadInitialState();
  }

  @override
  void dispose() {
    _manualController.dispose();
    super.dispose();
  }

  Future<void> _loadInitialState() async {
    await Future.wait([_refreshStatus(), _loadInitialIntent()]);
  }

  Future<void> _refreshStatus() async {
    try {
      final raw = await _phoneIntentChannel.invokeMapMethod<String, dynamic>(
        'getBridgeStatus',
      );
      if (!mounted) return;
      setState(() {
        _status = BridgeStatus.fromMap(raw);
        _loadingStatus = false;
      });
    } on PlatformException {
      if (mounted) setState(() => _loadingStatus = false);
    } on MissingPluginException {
      if (mounted) setState(() => _loadingStatus = false);
    }
  }

  Future<void> _loadInitialIntent() async {
    try {
      final payload = await _phoneIntentChannel
          .invokeMapMethod<String, dynamic>('getInitialPhoneIntent');
      _consumePayload(payload);
    } on PlatformException catch (error) {
      if (mounted) {
        setState(() => _error = error.message ?? 'No se pudo leer el intent.');
      }
    } on MissingPluginException {
      // Widget tests run without a native Android host.
    }
  }

  Future<void> _onNativeCall(MethodCall call) async {
    if (call.method == 'phoneIntentReceived') {
      _consumePayload(Map<String, dynamic>.from(call.arguments as Map));
    } else if (call.method == 'bridgeStatusChanged' && mounted) {
      setState(() {
        _status = BridgeStatus.fromMap(call.arguments as Map?);
        _loadingStatus = false;
      });
    }
  }

  void _consumePayload(Map<String, dynamic>? payload) {
    if (payload == null || !mounted) return;
    final eventId = payload['eventId'] as int?;
    if (eventId != null && eventId == _lastEventId) return;

    final raw = payload['number'] as String?;
    final action = payload['action'] as String?;
    final nativeError = payload['error'] as String?;
    final normalized = normalizePhone(raw);

    setState(() {
      _lastEventId = eventId;
      _number = normalized ?? raw;
      _intentAction = action;
      _error =
          nativeError ??
          (normalized == null
              ? 'Número no compatible con WhatsApp ($raw).'
              : null);
      if (_number != null) {
        _manualController.text = _number!;
      }
    });
  }

  Future<void> _setBridgeEnabled(bool enabled) async {
    try {
      final raw = await _phoneIntentChannel.invokeMapMethod<String, dynamic>(
        'setBridgeEnabled',
        {'enabled': enabled},
      );
      if (mounted) {
        setState(() => _status = BridgeStatus.fromMap(raw));
      }
    } on PlatformException catch (error) {
      if (mounted) {
        setState(
          () => _error = error.message ?? 'No se pudo actualizar el estado.',
        );
      }
    }
  }

  Future<void> _setAutoOpenDial(bool enabled) async {
    try {
      final raw = await _phoneIntentChannel.invokeMapMethod<String, dynamic>(
        'setAutoOpenDial',
        {'enabled': enabled},
      );
      if (mounted) {
        setState(() => _status = BridgeStatus.fromMap(raw));
      }
    } on PlatformException catch (error) {
      if (mounted) {
        setState(
          () => _error = error.message ?? 'No se pudo guardar la opción.',
        );
      }
    }
  }

  Future<void> _startFlowTest() async {
    try {
      final raw = await _phoneIntentChannel.invokeMapMethod<String, dynamic>(
        'startFlowTest',
      );
      if (mounted) {
        setState(() => _status = BridgeStatus.fromMap(raw));
      }
    } on PlatformException catch (error) {
      if (mounted) {
        setState(
          () => _error = error.message ?? 'No se pudo iniciar la prueba.',
        );
      }
    }
  }

  Future<void> _requestRole() async {
    try {
      final launched = await _phoneIntentChannel.invokeMethod<bool>(
        'requestCallRedirectionRole',
      );
      if (launched == false && mounted) {
        await _openDefaultSettings();
      }
    } on PlatformException {
      await _openDefaultSettings();
    }
  }

  Future<void> _openDefaultSettings() async {
    try {
      await _phoneIntentChannel.invokeMethod<void>('openDefaultAppsSettings');
    } on PlatformException catch (error) {
      if (mounted) {
        setState(() => _error = error.message ?? 'No se pudo abrir Ajustes.');
      }
    }
  }

  Future<void> _openWhatsApp(String raw) async {
    if (_openingWhatsApp) return;
    final normalized = normalizePhone(raw);
    if (normalized == null) {
      setState(() {
        _error =
            'Número inválido. Usa 8 dígitos (6 o 7…) para Bolivia o código de país (+591…).';
      });
      return;
    }

    setState(() {
      _openingWhatsApp = true;
      _error = null;
    });
    try {
      await _phoneIntentChannel.invokeMethod<String>('openWhatsApp', {
        'number': normalized,
      });
      await _refreshStatus();
    } on PlatformException catch (error) {
      if (mounted) {
        setState(() => _error = error.message ?? 'No se pudo abrir WhatsApp.');
      }
    } finally {
      if (mounted) setState(() => _openingWhatsApp = false);
    }
  }

  Future<void> _openPermissionSettings(String method) async {
    try {
      await _phoneIntentChannel.invokeMethod<void>(method);
    } on PlatformException catch (error) {
      if (mounted) {
        setState(() => _error = error.message ?? 'No se pudo abrir Ajustes.');
      }
    }
  }

  Future<void> _pasteAndOpen() async {
    final data = await Clipboard.getData(Clipboard.kTextPlain);
    final text = data?.text?.trim() ?? '';
    if (text.isEmpty) {
      if (mounted) {
        setState(() => _error = 'El portapapeles está vacío.');
      }
      return;
    }
    _manualController.text = text;
    await _openWhatsApp(text);
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final colors = theme.colorScheme;
    final showRoleSetup = _status.roleSupported && !_status.roleHeld;

    return Scaffold(
      appBar: AppBar(title: const Text('Puente a WhatsApp')),
      body: SafeArea(
        child: SingleChildScrollView(
          padding: const EdgeInsets.all(20),
          child: Center(
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 480),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  _buildFlowTestCard(theme),
                  const SizedBox(height: 12),
                  _buildStatusCard(theme, colors, showRoleSetup),
                  if (_error != null) ...[
                    const SizedBox(height: 12),
                    Card(
                      color: colors.errorContainer,
                      child: Padding(
                        padding: const EdgeInsets.all(14),
                        child: Text(
                          _error!,
                          style: TextStyle(color: colors.onErrorContainer),
                        ),
                      ),
                    ),
                  ],
                  if (_number != null) ...[
                    const SizedBox(height: 12),
                    Card(
                      child: Padding(
                        padding: const EdgeInsets.all(16),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.stretch,
                          children: [
                            Text(
                              'Número recibido${_intentAction != null ? ' ($_intentAction)' : ''}',
                              style: theme.textTheme.labelMedium,
                            ),
                            const SizedBox(height: 6),
                            SelectableText(
                              _number!,
                              style: theme.textTheme.headlineSmall,
                            ),
                            const SizedBox(height: 12),
                            FilledButton.icon(
                              onPressed: _openingWhatsApp
                                  ? null
                                  : () => _openWhatsApp(_number!),
                              icon: const Icon(Icons.chat_outlined),
                              label: Text(
                                _openingWhatsApp
                                    ? 'Abriendo WhatsApp...'
                                    : 'Abrir WhatsApp',
                              ),
                            ),
                          ],
                        ),
                      ),
                    ),
                  ],
                  const SizedBox(height: 12),
                  _buildQuickBridgeCard(theme),
                  const SizedBox(height: 12),
                  _buildInstructionsCard(theme),
                  const SizedBox(height: 20),
                  Text(
                    'Hecha Por Isildur',
                    textAlign: TextAlign.center,
                    style: theme.textTheme.bodySmall?.copyWith(
                      color: colors.onSurfaceVariant,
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

  Widget _buildFlowTestCard(ThemeData theme) {
    final route = _status.flowTestRoute;
    final message = switch (route) {
      'WAITING' =>
        'Prueba iniciada. Ve a Rider y toca Llamar. Si aparece «Abrir con», elige Puente a WhatsApp. Si se abre el marcador, vuelve aquí primero sin tocar el botón verde.',
      'DIRECT_LINK' =>
        'El número llegó directamente al puente, sin necesitar el botón verde. Con la apertura automática activada, el puente solicita abrir WhatsApp. Comprueba que apareció el chat correcto.',
      'CALL_REDIRECTION' =>
        'El puente recibió un intento de llamada. Si acabas de pulsar el botón verde en el marcador, este fue el recorrido usado. Este resultado no demuestra que Rider impida otras opciones.',
      _ =>
        'Comprueba si este celular puede abrir WhatsApp al tocar Llamar en Rider, sin pasar por el botón verde.',
    };
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text(
              'Prueba de acceso directo',
              style: theme.textTheme.titleMedium,
            ),
            const SizedBox(height: 8),
            Text(message),
            if (route == 'WAITING') ...[
              const SizedBox(height: 8),
              const Text(
                'Si al volver sigue este mensaje, el puente todavía no recibió el número. No confirma que Rider lo bloquee. Puedes continuar con el botón verde para comprobar el recorrido habitual.',
              ),
            ],
            if (!_status.autoOpenDial) ...[
              const SizedBox(height: 8),
              const Text('La apertura automática está desactivada.'),
              TextButton(
                onPressed: () => _setAutoOpenDial(true),
                child: const Text('Activar apertura automática'),
              ),
            ],
            const SizedBox(height: 8),
            OutlinedButton.icon(
              onPressed: _startFlowTest,
              icon: const Icon(Icons.route_outlined),
              label: Text(
                route == null ? 'Iniciar prueba con Rider' : 'Repetir prueba',
              ),
            ),
            if (route != null) ...[
              const SizedBox(height: 4),
              Text(
                'Se observa la última entrada al puente durante esta prueba. No se identifica la app de origen. Si Android cierra el puente, inicia la prueba otra vez.',
                style: theme.textTheme.bodySmall,
              ),
            ],
          ],
        ),
      ),
    );
  }

  Widget _buildStatusCard(
    ThemeData theme,
    ColorScheme colors,
    bool showRoleSetup,
  ) {
    final isReady =
        (!_status.roleSupported || _status.roleHeld) && _status.bridgeEnabled;

    return Card(
      color: showRoleSetup
          ? colors.tertiaryContainer
          : isReady
          ? colors.primaryContainer
          : colors.surfaceContainerHighest,
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              children: [
                Icon(
                  showRoleSetup
                      ? Icons.warning_amber_rounded
                      : isReady
                      ? Icons.check_circle_outline
                      : Icons.pause_circle_outline,
                  color: showRoleSetup
                      ? colors.onTertiaryContainer
                      : isReady
                      ? colors.onPrimaryContainer
                      : colors.onSurfaceVariant,
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: Text(
                    _loadingStatus
                        ? 'Verificando estado...'
                        : showRoleSetup
                        ? 'Falta activar redirección de llamadas'
                        : _status.bridgeEnabled
                        ? 'Intercepción de llamadas activa'
                        : 'Puente en pausa (llamadas normales)',
                    style: theme.textTheme.titleMedium?.copyWith(
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 8),
            Text(
              showRoleSetup
                  ? 'Permite que esta app intercepte el botón verde de llamar para cancelar la llamada normal y abrir WhatsApp al instante.'
                  : _status.roleSupported
                  ? 'Al tocar el botón verde, el puente cancela la llamada e intenta abrir WhatsApp. Si el teléfono impide el salto, toca la notificación «Continuar en WhatsApp».'
                  : 'En esta versión de Android, elige esta app en «Abrir con» al tocar Llamar en PedidosYa.',
              style: theme.textTheme.bodyMedium,
            ),
            if (showRoleSetup) ...[
              const SizedBox(height: 12),
              FilledButton.icon(
                onPressed: _requestRole,
                icon: const Icon(Icons.call_split_rounded),
                label: const Text('Activar redirección de llamadas'),
              ),
              TextButton(
                onPressed: _openDefaultSettings,
                child: const Text('Abrir Ajustes de apps predeterminadas'),
              ),
            ],
            if (_status.roleSupported) ...[
              const Divider(height: 24),
              const Text('Permitir el salto a WhatsApp'),
              const SizedBox(height: 8),
              Text(
                _status.overlayAllowed
                    ? 'Permiso de mostrar sobre otras apps activado.'
                    : 'Permite mostrar sobre otras apps para que Android pueda abrir el puente desde el marcador.',
              ),
              if (!_status.overlayAllowed)
                OutlinedButton(
                  onPressed: () =>
                      _openPermissionSettings('openBackgroundLaunchSettings'),
                  child: const Text('Permitir apertura desde el marcador'),
                ),
              if (_status.isXiaomi) ...[
                const SizedBox(height: 8),
                const Text(
                  'En Xiaomi / Redmi / POCO también entra en Otros permisos y permite «Mostrar ventanas emergentes mientras se ejecuta en segundo plano». MIUI controla ese permiso por separado.',
                ),
                OutlinedButton(
                  onPressed: () => _openPermissionSettings('openAppDetails'),
                  child: const Text('Abrir permisos de Xiaomi / Redmi'),
                ),
              ],
              if (!_status.notificationsEnabled) ...[
                const SizedBox(height: 8),
                const Text(
                  'Activa las notificaciones para continuar con un toque si Android bloquea la apertura automática.',
                ),
                OutlinedButton(
                  onPressed: () =>
                      _openPermissionSettings('enableNotifications'),
                  child: const Text('Activar notificación para continuar'),
                ),
              ],
              if (_status.handoffPending) ...[
                const SizedBox(height: 8),
                const Text(
                  'Apertura pendiente. Toca Reabrir para continuar en WhatsApp.',
                ),
              ],
              if (_status.lastError != null) ...[
                const SizedBox(height: 8),
                Text(_status.lastError!),
              ],
            ],
            const Divider(height: 24),
            SwitchListTile.adaptive(
              contentPadding: EdgeInsets.zero,
              title: const Text('Interceptar llamadas salientes'),
              subtitle: const Text(
                'Páusalo cuando quieras hacer una llamada normal. También disponible en el panel rápido.',
              ),
              value: _status.bridgeEnabled,
              onChanged: _setBridgeEnabled,
            ),
            SwitchListTile.adaptive(
              contentPadding: EdgeInsets.zero,
              title: const Text('Salto automático en enlaces tel:'),
              subtitle: const Text(
                'Abre WhatsApp directo sin pedir confirmación si Android envía el número a esta app.',
              ),
              value: _status.autoOpenDial,
              onChanged: _setAutoOpenDial,
            ),
            if (_status.lastNumber != null) ...[
              const Divider(height: 20),
              Row(
                children: [
                  Expanded(
                    child: Text(
                      'Último puente: ${_status.lastNumber}',
                      style: theme.textTheme.bodySmall,
                    ),
                  ),
                  TextButton(
                    onPressed: _openingWhatsApp
                        ? null
                        : () => _openWhatsApp(_status.lastNumber!),
                    child: const Text('Reabrir'),
                  ),
                ],
              ),
            ],
          ],
        ),
      ),
    );
  }

  Widget _buildQuickBridgeCard(ThemeData theme) => Card(
    child: Padding(
      padding: const EdgeInsets.all(16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text('Envío rápido / prueba', style: theme.textTheme.titleSmall),
          const SizedBox(height: 10),
          TextField(
            controller: _manualController,
            keyboardType: TextInputType.phone,
            decoration: const InputDecoration(
              labelText: 'Número del cliente',
              hintText: '71234567 o +59171234567',
              border: OutlineInputBorder(),
              prefixIcon: Icon(Icons.phone_outlined),
            ),
            onSubmitted: _openWhatsApp,
          ),
          const SizedBox(height: 10),
          Row(
            children: [
              Expanded(
                child: OutlinedButton.icon(
                  onPressed: _openingWhatsApp ? null : _pasteAndOpen,
                  icon: const Icon(Icons.content_paste_go_outlined),
                  label: const Text('Pegar y abrir'),
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: FilledButton.icon(
                  onPressed: _openingWhatsApp
                      ? null
                      : () => _openWhatsApp(_manualController.text),
                  icon: const Icon(Icons.chat_outlined),
                  label: const Text('Abrir WhatsApp'),
                ),
              ),
            ],
          ),
        ],
      ),
    ),
  );

  Widget _buildInstructionsCard(ThemeData theme) => Card(
    child: Padding(
      padding: const EdgeInsets.all(16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text('Cómo usarlo en PedidosYa', style: theme.textTheme.titleSmall),
          const SizedBox(height: 8),
          const Text('1. En PedidosYa, toca «Llamar» al cliente.'),
          const SizedBox(height: 4),
          const Text(
            '2. Si aparece «Abrir con», elige Puente a WhatsApp para abrir el chat directamente. Si se abre el teclado del teléfono con el número escrito, toca el botón verde de llamar.',
          ),
          const SizedBox(height: 4),
          const Text(
            '3. El puente cancelará la llamada normal e intentará abrir WhatsApp. Si no salta al chat, toca la notificación «Continuar en WhatsApp» o abre el puente y toca Reabrir.',
          ),
          const SizedBox(height: 10),
          Text(
            'Xiaomi / Redmi: en Info de la app → Otros permisos, permite «Mostrar ventanas emergentes mientras se ejecuta en segundo plano». Este permiso es distinto de mostrar sobre otras apps.',
            style: theme.textTheme.bodySmall,
          ),
        ],
      ),
    ),
  );
}
