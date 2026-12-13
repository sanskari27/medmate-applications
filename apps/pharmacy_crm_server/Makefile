.PHONY: format format-check test verify package

format:
	./mvnw -B spotless:apply

format-check:
	./mvnw -B spotless:check

test:
	./mvnw -B test

verify:
	./mvnw -B verify

package:
	./mvnw -B -DskipTests package
