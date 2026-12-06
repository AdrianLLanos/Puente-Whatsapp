import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:puente_whatsapp/main.dart';

void main() {
  group('normalizePhone', () {
    test('normalizes 8-digit Bolivian mobile numbers', () {
      expect(normalizePhone('71234567'), '+59171234567');
      expect(normalizePhone('612-345-67'), '+59161234567');
      expect(normalizePhone('tel:71234567'), '+59171234567');
    });

    test('normalizes explicit +591, 591, and 00 prefixes', () {
      expect(normalizePhone('+591 7123 4567'), '+59171234567');
      expect(normalizePhone('59171234567'), '+59171234567');
      expect(normalizePhone('0059171234567'), '+59171234567');
      expect(normalizePhone('+5491112345678'), '+5491112345678');
    });

    test('rejects emergency codes, USSD, and ambiguous local numbers', () {
      expect(normalizePhone('911'), isNull);
      expect(normalizePhone('110'), isNull);
      expect(normalizePhone('*123#'), isNull);
      expect(normalizePhone('22123456'), isNull);
      expect(normalizePhone(''), isNull);
    });
  });

  testWidgets('renders bridge controls and quick send form', (tester) async {
    await tester.pumpWidget(const PuenteApp());
    await tester.pumpAndSettle();

    expect(find.text('Puente a WhatsApp'), findsOneWidget);
    expect(find.text('Interceptar llamadas salientes'), findsOneWidget);
    expect(find.text('Envío rápido / prueba'), findsOneWidget);
    expect(find.widgetWithText(FilledButton, 'Abrir WhatsApp'), findsOneWidget);
  });

  testWidgets('shows Redmi recovery instructions for a pending handoff', (
    tester,
  ) async {
    const channel = MethodChannel('com.example.puente_whatsapp/phone_intents');
    final calls = <String>[];
    tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(channel, (
      call,
    ) async {
      calls.add(call.method);
      if (call.method == 'getBridgeStatus') {
        return {
          'bridgeEnabled': true,
          'autoOpenDial': true,
          'roleSupported': true,
          'roleAvailable': true,
          'roleHeld': true,
          'isXiaomi': true,
          'handoffPending': true,
          'lastNumber': '+59170000000',
        };
      }
      return null;
    });
    addTearDown(
      () => tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
        channel,
        null,
      ),
    );
    await tester.pumpWidget(const PuenteApp());
    await tester.pumpAndSettle();

    expect(find.text('Intercepción de llamadas activa'), findsOneWidget);
    expect(
      find.text('Apertura pendiente. Toca Reabrir para continuar en WhatsApp.'),
      findsOneWidget,
    );
    final overlay = find.text('Permitir apertura desde el marcador');
    await tester.ensureVisible(overlay);
    await tester.tap(overlay);
    await tester.pumpAndSettle();
    expect(calls, contains('openBackgroundLaunchSettings'));

    final permissions = find.text('Abrir permisos de Xiaomi / Redmi');
    await tester.ensureVisible(permissions);
    await tester.tap(permissions);
    await tester.pumpAndSettle();
    expect(calls, contains('openAppDetails'));

    final notifications = find.text('Activar notificación para continuar');
    await tester.ensureVisible(notifications);
    await tester.tap(notifications);
    await tester.pumpAndSettle();
    expect(calls, contains('enableNotifications'));

    final reopen = find.text('Reabrir');
    await tester.ensureVisible(reopen);
    await tester.tap(reopen);
    await tester.pumpAndSettle();
    expect(calls, contains('openWhatsApp'));
  });

  testWidgets('a fresh Rider test does not reuse an earlier direct result', (
    tester,
  ) async {
    const channel = MethodChannel('com.example.puente_whatsapp/phone_intents');
    var status = <String, Object>{
      'bridgeEnabled': true,
      'autoOpenDial': true,
      'roleSupported': true,
      'roleAvailable': true,
      'roleHeld': true,
      'flowTestRoute': 'DIRECT_LINK',
    };
    tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(channel, (
      call,
    ) async {
      if (call.method == 'startFlowTest') {
        status = {...status, 'flowTestRoute': 'WAITING'};
        return status;
      }
      if (call.method == 'getBridgeStatus') return status;
      return null;
    });
    addTearDown(
      () => tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
        channel,
        null,
      ),
    );
    await tester.pumpWidget(const PuenteApp());
    await tester.pumpAndSettle();
    expect(find.textContaining('El número llegó directamente'), findsOneWidget);

    await tester.tap(find.text('Repetir prueba'));
    await tester.pumpAndSettle();
    expect(find.textContaining('El número llegó directamente'), findsNothing);
    expect(find.textContaining('Prueba iniciada.'), findsOneWidget);
    expect(
      find.textContaining('No confirma que Rider lo bloquee.'),
      findsOneWidget,
    );

    status = {...status, 'flowTestRoute': 'CALL_REDIRECTION'};
    tester.binding.channelBuffers.push(
      channel.name,
      const StandardMethodCodec().encodeMethodCall(
        MethodCall('bridgeStatusChanged', status),
      ),
      (_) {},
    );
    await tester.pumpAndSettle();
    expect(
      find.textContaining('El puente recibió un intento de llamada.'),
      findsOneWidget,
    );
    expect(find.textContaining('Prueba iniciada.'), findsNothing);
    expect(
      find.textContaining('no demuestra que Rider impida'),
      findsOneWidget,
    );
  });
}
