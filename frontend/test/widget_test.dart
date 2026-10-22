
import 'package:flutter_test/flutter_test.dart';
import 'package:employee_mobile_app/main.dart';

void main() {
  testWidgets('Employee transport app starts', (WidgetTester tester) async {
    await tester.pumpWidget(const EmployeeTransportApp());

    expect(find.text('Employee Transport'), findsOneWidget);
  });
}
