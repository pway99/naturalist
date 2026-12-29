package com.naturalist.console;

import com.naturalist.observability.Observer;
import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

// Register every rdbms adapter's package-private @Mapper interface as a bean so the
// scanned @DomainService repositories can be constructed. Scoped to @Mapper so only the
// mapper interfaces are swept in, across all domains that ship an rdbms adapter.
@MapperScan(basePackages = "com.naturalist", annotationClass = Mapper.class)
@SpringBootApplication(scanBasePackages = "com.naturalist")
public class ConsoleApplication {

    private static final Observer observer = Observer.forClass(ConsoleApplication.class);

    static void main(String[] args) {
        observer.arguments("main", i -> i
                .notNull(args, "args"))
                .throwWhenInvalid();
        // Set BEFORE SpringApplication.run so TestEntitySource captures the value
        // when its class loads. See docs/plans/runtime-data-persistence.md for the
        // structural invariant: console writes flush to source-tree JSON; tests
        // never set this property and so see false for the test JVM's lifetime.
        System.setProperty("naturalist.persistence.enabled", "true");
        SpringApplication.run(ConsoleApplication.class, args);
    }
}
