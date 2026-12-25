package sqlg3.preprocess;

import java.io.PrintStream;
import java.nio.charset.Charset;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.SQLException;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Function;

final class CmdOption<T> {

    private final String name;
    private final Class<T> type;
    private final BiConsumer<OptionsBuilder, T> assign;
    private final Function<String, T> parse;

    private CmdOption(String name, Class<T> type, BiConsumer<OptionsBuilder, T> assign, Function<String, T> parse) {
        this.name = name;
        this.type = type;
        this.assign = assign;
        this.parse = parse;
    }

    private void assign(OptionsBuilder builder, String str) {
        assign.accept(builder, parse.apply(str));
    }

    private static <T> CmdOption<T> opt(String name, Class<T> type, BiConsumer<OptionsBuilder, T> assign, Function<String, T> parse) {
        return new CmdOption<>(name, type, assign, parse);
    }

    private static CmdOption<String> str(String name, BiConsumer<OptionsBuilder, String> assign) {
        return opt(name, String.class, assign, Function.identity());
    }

    private static CmdOption<Path> path(String name, BiConsumer<OptionsBuilder, Path> assign) {
        return opt(name, Path.class, assign, Paths::get);
    }

    private static CmdOption<Boolean> bool(String name, BiConsumer<OptionsBuilder, Boolean> assign) {
        return opt(name, Boolean.class, assign, Boolean::parseBoolean);
    }

    private static List<CmdOption<?>> options() {
        return Arrays.asList(
            path("tmpDir", (b, value) -> b.tmpDir = value),
            bool("cleanup", (b, value) -> b.cleanup = value.booleanValue()),
            str("classpath", (b, value) -> b.classpath = value),
            bool("unpreprocess", (b, value) -> b.unpreprocess = value.booleanValue()),
            bool("addInterface", (b, value) -> b.addInterface = value.booleanValue()),
            bool("txrpc", (b, value) -> b.txrpc = value.booleanValue()),
            path("srcRoot", (b, value) -> b.srcRoot = value),
            path("destRoot", (b, value) -> b.destRoot = value),
            str("ifacePack", (b, value) -> b.ifacePack = value),
            opt("encoding", Charset.class, (b, value) -> b.encoding = value, Charset::forName),
            opt("tabSize", Integer.class, (b, value) -> b.tabSize = value.intValue(), Integer::parseInt),
            str("driverClass", (b, value) -> b.driverClass = value),
            str("mapperClass", (b, value) -> b.mapperClass = value),
            str("checkerClass", (b, value) -> b.checkerClass = value),
            str("url", (b, value) -> b.url = value),
            str("user", (b, value) -> b.user = value),
            str("password", (b, value) -> b.pass = value),
            opt("warn", SQLGWarn.class, (b, value) -> b.warn = value, SQLGWarn::valueOf),
            str("log", (b, value) -> b.log = value),
            str("runtimeMapperClass", (b, value) -> b.runtimeMapperClass = value),
            str("javacOption", (b, value) -> b.javacOptions.add(value))
        );
    }

    private static String optionName(String arg) {
        for (int i = 0; i < arg.length(); i++) {
            char ch = arg.charAt(i);
            if (ch != '-') {
                if (i == 0)
                    return null;
                return arg.substring(i);
            }
        }
        return null;
    }

    private static void help(PrintStream out, String main) {
        out.println(main + " -option1 value1 -option2 value2 ... file1 file2 ...");
        out.println("Possible options:");
        options()
            .stream()
            .sorted(Comparator.comparing(o -> o.name))
            .forEach(o -> out.println("  -" + o.name + " <" + o.type.getSimpleName() + ">"));
    }

    @SuppressWarnings("UseOfSystemOutOrSystemErr")
    public static void main(String[] args) {
        Map<String, CmdOption<?>> options = new HashMap<>();
        for (CmdOption<?> option : options()) {
            options.put(option.name.toLowerCase(), option);
        }
        OptionsBuilder builder = new OptionsBuilder();
        List<Path> files = new ArrayList<>();
        int i = 0;
        PrintStream needHelp = args.length > 0 ? null : System.out;
        while (i < args.length) {
            String arg = args[i];
            String optionName = optionName(arg);
            if (optionName != null) {
                CmdOption<?> option = options.get(optionName.toLowerCase());
                if (option == null || i + 1 >= args.length) {
                    needHelp = System.err;
                    break;
                }
                option.assign(builder, args[i + 1]);
                i += 2;
            } else {
                files.add(Paths.get(arg));
                i++;
            }
        }
        if (needHelp != null) {
            help(needHelp, Main.class.getName());
            System.exit(1);
        } else {
            try {
                new Main(builder.build()).processFiles(files);
            } catch (PreprocessException ex) {
                Throwable cause = ex.getCause();
                if (cause == null || cause instanceof SQLException) {
                    System.err.println(ex.getMessage());
                } else {
                    System.err.println(cause.getClass().getName() + ": " + ex.getMessage());
                }
                System.exit(2);
            }
        }
    }
}
