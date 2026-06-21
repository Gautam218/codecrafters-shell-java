import java.util.Scanner;

public class Main {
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
            } else if (command.equals("type")) {
                if (parts.length > 1) {
                    String target = parts[1];
                    if (target.equals("echo") || target.equals("exit") || target.equals("type")) {
                        System.out.println(target + " is a shell builtin");
                    } else {
                        String pathEnv = System.getenv("PATH");
                        String foundPath = null;
                        if (pathEnv != null) {
                            String[] paths = pathEnv.split(java.io.File.pathSeparator);
                            for (String p : paths) {
                                java.io.File file = new java.io.File(p, target);
                                if (file.exists() && file.isFile() && file.canExecute()) {
                                    foundPath = file.getAbsolutePath();
                                    break;
                                }
                            }
                        }
                        if (foundPath != null) {
                            System.out.println(target + " is " + foundPath);
                        } else {
                            System.out.println(target + ": not found");
                        }
                    }
                }
            } else {
                System.out.println(input + ": command not found");
            }
        }
    }
}
