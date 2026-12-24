package com.naturalist.console;

import com.naturalist.observability.Observer;
import gg.jte.CodeResolver;
import gg.jte.ContentType;
import gg.jte.TemplateEngine;
import gg.jte.TemplateNotFoundException;
import gg.jte.resolve.DirectoryCodeResolver;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Wires the JTE template engine. By default it renders the templates the
 * build compiled onto the classpath, which is the only mode a packaged jar
 * can run: it has neither the sources nor a classpath javac can read.
 *
 * <p>With {@code gg.jte.development-mode} on ({@code spring-boot:run} and the
 * app's tests), templates compile from source as they are edited, and their
 * roots are discovered from the project layout. A new domain-console module
 * needs the standard {@code <module>/src/main/jte} directory, a dependency
 * entry in this module's {@code pom.xml}, and a line in that POM's
 * {@code gather-templates} execution.
 *
 * <p>Three predictable parents are scanned:
 * <ul>
 *   <li>{@code apps/*}/src/main/jte — the application shell and any other
 *       deployment artifact colocated under apps/.</li>
 *   <li>{@code domains/<domain>/<domain>-console}/src/main/jte — every
 *       domain console module follows this path.</li>
 *   <li>{@code external-authorities/<authority>/<authority>-console}/src/main/jte — an
 *       external authority's browser, such as EOL's.</li>
 * </ul>
 */
@Configuration
class JteConfiguration {

    private static final Observer observer = Observer.forClass(JteConfiguration.class);

    @Bean
    TemplateEngine jteTemplateEngine(@Value("${gg.jte.development-mode:false}") boolean developmentMode) {
        if (!developmentMode) {
            return TemplateEngine.createPrecompiled(ContentType.Html);
        }
        Path projectRoot = findProjectRoot();
        List<Path> roots = discoverTemplateRoots(projectRoot);
        List<DirectoryCodeResolver> resolvers = roots.stream()
                .map(DirectoryCodeResolver::new)
                .toList();
        JteConfiguration.CompositeCodeResolver codeResolver = new CompositeCodeResolver(resolvers);
        return TemplateEngine.create(codeResolver, projectRoot.resolve("jte-classes"), ContentType.Html, getClass().getClassLoader());
    }

    private Path findProjectRoot() {
        Path dir = Path.of("").toAbsolutePath();
        while (dir != null) {
            if (Files.exists(dir.resolve("pom.xml")) && Files.isDirectory(dir.resolve("kernels"))) {
                return dir;
            }
            dir = dir.getParent();
        }
        throw new IllegalStateException("Could not locate project root from " + Path.of("").toAbsolutePath());
    }

    /**
     * Walk the predictable console-host parents — {@code apps/*}, {@code domains/<domain>/*} and
     * {@code external-authorities/<authority>/*} — and collect every existing
     * {@code <module>/src/main/jte} directory. Order is stable: app shell
     * roots first (so the layout templates resolve before any domain
     * shadows them), then domain consoles in directory iteration order.
     */
    private List<Path> discoverTemplateRoots(Path projectRoot) {
        ArrayList<Path> roots = new ArrayList<Path>();
        addJteRootsUnder(projectRoot.resolve("apps"), roots);
        for (String group : List.of("domains", "external-authorities")) {
            Path groupDir = projectRoot.resolve(group);
            if (Files.isDirectory(groupDir)) {
                for (Path context : list(groupDir)) {
                    addJteRootsUnder(context, roots);
                }
            }
        }
        return roots;
    }

    private void addJteRootsUnder(Path parent, List<Path> roots) {
        if (!Files.isDirectory(parent)) return;
        for (Path child : list(parent)) {
            Path jte = child.resolve("src/main/jte");
            if (Files.isDirectory(jte)) {
                roots.add(jte);
            }
        }
    }

    private static List<Path> list(Path dir) {
        try (Stream<Path> stream = Files.list(dir)) {
            return stream.filter(Files::isDirectory).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private record CompositeCodeResolver(List<DirectoryCodeResolver> resolvers) implements CodeResolver {

        @Override
        public String resolve(String name) {
            for (DirectoryCodeResolver resolver : resolvers) {
                String result = resolver.resolve(name);
                if (result != null) {
                    return result;
                }
            }
            return null;
        }

        @Override
        public String resolveRequired(String name) throws TemplateNotFoundException {
            String template = resolve(name);
            observer.state("resolveRequired", s -> s.notNull(template, "template"))
                    .throwWhenInvalid(() -> new TemplateNotFoundException("Template not found: " + name));
            return template;
        }

        @Override
        public boolean exists(String name) {
            return resolvers.stream().anyMatch(r -> r.exists(name));
        }

        @Override
        public long getLastModified(String name) {
            for (DirectoryCodeResolver resolver : resolvers) {
                if (resolver.exists(name)) {
                    return resolver.getLastModified(name);
                }
            }
            return 0;
        }

        @Override
        public List<String> resolveAllTemplateNames() {
            ArrayList<String> names = new ArrayList<String>();
            for (DirectoryCodeResolver resolver : resolvers) {
                names.addAll(resolver.resolveAllTemplateNames());
            }
            return names;
        }
    }
}
