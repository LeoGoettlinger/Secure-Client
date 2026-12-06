import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Ein kleiner Ersatz fuer den JUnit-Laeufer.
 *
 * <p>Er fuehrt die Methoden aus, die mit {@code @Test} markiert sind, und meldet jede
 * Abweichung. Er wird nur von {@code scripts/run_local_tests.sh} benutzt - die CI benutzt das
 * echte JUnit ueber Gradle.</p>
 */
public class Runner {
	public static void main(String[] args) throws Exception {
		int passed = 0;
		int failed = 0;
		List<String> failures = new ArrayList<>();

		for (String name : args) {
			Class<?> type = Class.forName(name);
			List<Method> tests = new ArrayList<>();

			for (Method method : type.getDeclaredMethods()) {
				for (var annotation : method.getAnnotations()) {
					if (annotation.annotationType().getName().equals("org.junit.jupiter.api.Test")) {
						tests.add(method);
					}
				}
			}

			tests.sort(Comparator.comparing(Method::getName));

			System.out.println();
			System.out.println(type.getSimpleName() + " (" + tests.size() + " Tests)");

			for (Method test : tests) {
				test.setAccessible(true);

				try {
					Constructor<?> constructor = type.getDeclaredConstructor();
					constructor.setAccessible(true);
					test.invoke(constructor.newInstance());
					System.out.println("  PASS  " + test.getName());
					passed++;
				} catch (InvocationTargetException e) {
					System.out.println("  FAIL  " + test.getName() + ": " + e.getCause());
					failures.add(type.getSimpleName() + "." + test.getName() + ": " + e.getCause());
					failed++;
				}
			}
		}

		System.out.println();
		System.out.println("========================================");
		System.out.println("Tests: " + (passed + failed) + " | bestanden: " + passed
				+ " | fehlgeschlagen: " + failed);

		for (String failure : failures) {
			System.out.println("  FEHLER: " + failure);
		}

		System.exit(failed == 0 ? 0 : 1);
	}
}
