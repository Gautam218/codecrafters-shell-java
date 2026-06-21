import java.util.Scanner;

public class Main {
    private static String getPath(String command) {
        String pathEnv = System.getenv("PATH");
        if (pathEnv != null) {
            String[] paths = pathEnv.split(java.io.File.pathSeparator);
            for (String p : paths) {
                java.io.File file = new java.io.File(p, command);
                if (file.exists() && file.isFile() && file.canExecute()) {
                    return file.getAbsolutePath();
                }
            }
        }
        return null;
    }

    public static void main(String[] args) throws Exception {
        Scanner scanner = new Scanner(System.in);
        while (true) {
            System.out.print("$ ");
            if (!scanner.hasNextLine()) {
                break;
            }
            String input = scanner.nextLine().trim();
            if (input.isEmpty()) continue;

            String[] parts = input.split(" ");
            String command = parts[0];

            if (command.equals("exit")) {
                int exitCode = 0;
                if (parts.length > 1) {
                    try {
                        exitCode = Integer.parseInt(parts[1]);
                    } catch (NumberFormatException e) {
                        // fallback to 0
                    }
                }
                System.exit(exitCode);
            } else if (command.equals("echo")) {
                System.out.println(input.substring(command.length() + 1));
            } else if (command.equals("pwd")) {
                System.out.println(System.getProperty("user.dir"));
            } else if (command.equals("cd")) {
                if (parts.length > 1) {
                    String path = parts[1];
                    String currentDir = System.getProperty("user.dir");
                    java.io.File dir;
                    if (path.startsWith("~")) {
                        String home = System.getenv("HOME");
                        if (home == null) home = System.getProperty("user.home");
                        dir = new java.io.File(path.replaceFirst("^~", home));
                    } else {
                        dir = new java.io.File(path);
                        if (!dir.isAbsolute()) {
                            dir = new java.io.File(currentDir, path);
                        }
                    }

                    try {
                        dir = dir.getCanonicalFile();
                    } catch (Exception e) {
                        dir = dir.getAbsoluteFile();
                    }

                    if (dir.exists() && dir.isDirectory()) {
                        System.setProperty("user.dir", dir.getAbsolutePath());
                    } else {
                        System.out.println("cd: " + path + ": No such file or directory");
                    }
                }
            } else if (command.equals("type")) {
                if (parts.length > 1) {
                    String target = parts[1];
                    if (target.equals("echo") || target.equals("exit") || target.equals("type") || target.equals("pwd") || target.equals("cd")) {
                        System.out.println(target + " is a shell builtin");
                    } else {
                        String foundPath = getPath(target);
                        if (foundPath != null) {
                            System.out.println(target + " is " + foundPath);
                        } else {
                            System.out.println(target + ": not found");
                        }
                    }
                }
            } else {
                String foundPath = getPath(command);
                if (foundPath != null) {
                    try {
                        ProcessBuilder pb = new ProcessBuilder(parts);
                        pb.directory(new java.io.File(System.getProperty("user.dir")));
                        pb.inheritIO();
                        Process process = pb.start();
                        process.waitFor();
                    } catch (Exception e) {
                        System.out.println("Error: " + e.getMessage());
                    }
                } else {
                    System.out.println(input + ": command not found");
                }
            }
        }
    }
}
