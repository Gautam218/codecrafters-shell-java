import java.util.Scanner;

public class Main {
    private static java.util.List<String> parseInput(String input) {
        java.util.List<String> tokens = new java.util.ArrayList<>();
        StringBuilder currentToken = new StringBuilder();
        boolean inSingleQuote = false;
        boolean inDoubleQuote = false;
        boolean inToken = false;
        
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            
            if (inSingleQuote) {
                if (c == '\'') {
                    inSingleQuote = false;
                } else {
                    currentToken.append(c);
                }
            } else if (inDoubleQuote) {
                if (c == '"') {
                    inDoubleQuote = false;
                } else if (c == '\\') {
                    if (i + 1 < input.length()) {
                        char next = input.charAt(i + 1);
                        if (next == '\\' || next == '$' || next == '"' || next == '\n') {
                            currentToken.append(next);
                            i++; // skip next
                        } else {
                            currentToken.append(c); // append the backslash literally
                        }
                    } else {
                        currentToken.append(c);
                    }
                } else {
                    currentToken.append(c);
                }
            } else {
                if (c == '\\') {
                    if (i + 1 < input.length()) {
                        currentToken.append(input.charAt(i + 1));
                        i++;
                        inToken = true;
                    }
                } else if (c == '\'') {
                    inSingleQuote = true;
                    inToken = true;
                } else if (c == '"') {
                    inDoubleQuote = true;
                    inToken = true;
                } else if (c == ' ') {
                    if (inToken) {
                        tokens.add(currentToken.toString());
                        currentToken.setLength(0);
                        inToken = false;
                    }
                } else {
                    currentToken.append(c);
                    inToken = true;
                }
            }
        }
        if (inToken) {
            tokens.add(currentToken.toString());
        }
        return tokens;
    }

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

    static class Job {
        int id;
        Process process;
        String command;
        public Job(int id, Process process, String command) {
            this.id = id;
            this.process = process;
            this.command = command;
        }
    }
    static java.util.List<Job> backgroundJobs = new java.util.ArrayList<>();
    static int nextJobId = 1;

    public static void main(String[] args) throws Exception {
        Scanner scanner = new Scanner(System.in);
        while (true) {
            for (int i = 0; i < backgroundJobs.size(); i++) {
                Job job = backgroundJobs.get(i);
                if (!job.process.isAlive()) {
                    char sign = ' ';
                    if (i == backgroundJobs.size() - 1) {
                        sign = '+';
                    } else if (i == backgroundJobs.size() - 2) {
                        sign = '-';
                    }
                    System.out.println("[" + job.id + "]" + sign + "  Done                    " + job.command);
                }
            }
            backgroundJobs.removeIf(j -> !j.process.isAlive());

            System.out.print("$ ");
            if (!scanner.hasNextLine()) {
                break;
            }
            String input = scanner.nextLine().trim();
            if (input.isEmpty()) continue;

            java.util.List<String> tokens = parseInput(input);
            if (tokens.isEmpty()) continue;
            
            boolean runInBackground = false;
            if (tokens.get(tokens.size() - 1).equals("&")) {
                runInBackground = true;
                tokens.remove(tokens.size() - 1);
            }
            if (tokens.isEmpty()) continue;
            
            String redirectOutput = null;
            boolean appendOutput = false;
            String redirectError = null;
            boolean appendError = false;
            for (int i = 0; i < tokens.size(); i++) {
                String t = tokens.get(i);
                if (t.equals(">") || t.equals("1>") || t.equals(">>") || t.equals("1>>")) {
                    if (i + 1 < tokens.size()) {
                        redirectOutput = tokens.get(i + 1);
                        appendOutput = t.equals(">>") || t.equals("1>>");
                        tokens.remove(i);
                        tokens.remove(i);
                        i--;
                    }
                } else if (t.equals("2>") || t.equals("2>>")) {
                    if (i + 1 < tokens.size()) {
                        redirectError = tokens.get(i + 1);
                        appendError = t.equals("2>>");
                        tokens.remove(i);
                        tokens.remove(i);
                        i--;
                    }
                }
            }
            
            if (tokens.isEmpty()) continue;

            java.util.List<java.util.List<String>> pipelines = new java.util.ArrayList<>();
            java.util.List<String> currentPipe = new java.util.ArrayList<>();
            for (String t : tokens) {
                if (t.equals("|")) {
                    pipelines.add(currentPipe);
                    currentPipe = new java.util.ArrayList<>();
                } else {
                    currentPipe.add(t);
                }
            }
            pipelines.add(currentPipe);

            if (pipelines.size() > 1) {
                java.io.InputStream currentInput = null;
                java.util.List<Process> externalProcesses = new java.util.ArrayList<>();

                for (int pIdx = 0; pIdx < pipelines.size(); pIdx++) {
                    java.util.List<String> pipeCmd = pipelines.get(pIdx);
                    if (pipeCmd.isEmpty()) continue;
                    
                    String cmdName = pipeCmd.get(0);
                    boolean isBuiltin = cmdName.equals("echo") || cmdName.equals("exit") || cmdName.equals("pwd") || cmdName.equals("cd") || cmdName.equals("type") || cmdName.equals("jobs");
                    boolean isLast = (pIdx == pipelines.size() - 1);

                    if (isBuiltin) {
                        if (currentInput != null) {
                            java.io.InputStream inToDiscard = currentInput;
                            new Thread(() -> { try { while(inToDiscard.read() != -1); } catch(Exception e){} }).start();
                        }
                        
                        java.io.PrintStream oldOut = System.out;
                        java.io.ByteArrayOutputStream baos = null;
                        
                        if (!isLast) {
                            baos = new java.io.ByteArrayOutputStream();
                            System.setOut(new java.io.PrintStream(baos));
                        } else {
                            if (redirectOutput != null) {
                                java.io.File f = new java.io.File(redirectOutput);
                                if (!f.isAbsolute()) f = new java.io.File(System.getProperty("user.dir"), redirectOutput);
                                if (f.getParentFile() != null) f.getParentFile().mkdirs();
                                try { System.setOut(new java.io.PrintStream(new java.io.FileOutputStream(f, appendOutput))); } catch (Exception e) {}
                            }
                        }

                        if (cmdName.equals("exit")) {
                            int exitCode = 0;
                            if (pipeCmd.size() > 1) { try { exitCode = Integer.parseInt(pipeCmd.get(1)); } catch (Exception e) {} }
                            System.exit(exitCode);
                        } else if (cmdName.equals("echo")) {
                            System.out.println(String.join(" ", pipeCmd.subList(1, pipeCmd.size())));
                        } else if (cmdName.equals("pwd")) {
                            System.out.println(System.getProperty("user.dir"));
                        } else if (cmdName.equals("cd")) {
                            if (pipeCmd.size() > 1) {
                                String path = pipeCmd.get(1);
                                String currentDir = System.getProperty("user.dir");
                                java.io.File dir;
                                if (path.startsWith("~")) {
                                    String home = System.getenv("HOME");
                                    if (home == null) home = System.getProperty("user.home");
                                    dir = new java.io.File(path.replaceFirst("^~", home));
                                } else {
                                    dir = new java.io.File(path);
                                    if (!dir.isAbsolute()) dir = new java.io.File(currentDir, path);
                                }
                                try { dir = dir.getCanonicalFile(); } catch (Exception e) { dir = dir.getAbsoluteFile(); }
                                if (dir.exists() && dir.isDirectory()) System.setProperty("user.dir", dir.getAbsolutePath());
                                else System.out.println("cd: " + path + ": No such file or directory");
                            }
                        } else if (cmdName.equals("type")) {
                            if (pipeCmd.size() > 1) {
                                String target = pipeCmd.get(1);
                                if (target.equals("echo") || target.equals("exit") || target.equals("type") || target.equals("pwd") || target.equals("cd") || target.equals("jobs")) {
                                    System.out.println(target + " is a shell builtin");
                                } else {
                                    String foundPath = getPath(target);
                                    if (foundPath != null) System.out.println(target + " is " + foundPath);
                                    else System.out.println(target + ": not found");
                                }
                            }
                        } else if (cmdName.equals("jobs")) {
                            for (int i = 0; i < backgroundJobs.size(); i++) {
                                Job job = backgroundJobs.get(i);
                                char sign = ' ';
                                if (i == backgroundJobs.size() - 1) sign = '+';
                                else if (i == backgroundJobs.size() - 2) sign = '-';
                                if (job.process.isAlive()) System.out.println("[" + job.id + "]" + sign + "  Running                 " + job.command + " &");
                                else System.out.println("[" + job.id + "]" + sign + "  Done                    " + job.command);
                            }
                            backgroundJobs.removeIf(j -> !j.process.isAlive());
                        }

                        if (!isLast) {
                            System.out.flush();
                            System.setOut(oldOut);
                            currentInput = new java.io.ByteArrayInputStream(baos.toByteArray());
                        } else {
                            if (redirectOutput != null) {
                                System.out.close();
                                System.setOut(oldOut);
                            }
                        }
                    } else {
                        String foundPath = getPath(cmdName);
                        if (foundPath == null) {
                            System.out.println(cmdName + ": command not found");
                            if (!isLast) currentInput = new java.io.ByteArrayInputStream(new byte[0]);
                            continue;
                        }

                        ProcessBuilder pb = new ProcessBuilder(pipeCmd);
                        pb.directory(new java.io.File(System.getProperty("user.dir")));
                        
                        if (currentInput != null) pb.redirectInput(ProcessBuilder.Redirect.PIPE);
                        else pb.redirectInput(ProcessBuilder.Redirect.INHERIT);
                        
                        if (!isLast) pb.redirectOutput(ProcessBuilder.Redirect.PIPE);
                        else {
                            if (redirectOutput != null) {
                                java.io.File f = new java.io.File(redirectOutput);
                                if (!f.isAbsolute()) f = new java.io.File(System.getProperty("user.dir"), redirectOutput);
                                if (f.getParentFile() != null) f.getParentFile().mkdirs();
                                if (appendOutput) pb.redirectOutput(ProcessBuilder.Redirect.appendTo(f));
                                else pb.redirectOutput(f);
                            } else {
                                pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                            }
                        }
                        
                        pb.redirectError(ProcessBuilder.Redirect.INHERIT);
                        
                        try {
                            Process process = pb.start();
                            externalProcesses.add(process);
                            
                            if (currentInput != null) {
                                java.io.InputStream in = currentInput;
                                java.io.OutputStream out = process.getOutputStream();
                                new Thread(() -> {
                                    try {
                                        byte[] buf = new byte[8192];
                                        int n;
                                        while ((n = in.read(buf)) != -1) {
                                            out.write(buf, 0, n);
                                            out.flush();
                                        }
                                        out.close();
                                    } catch (Exception e) {}
                                }).start();
                            } else {
                                process.getOutputStream().close();
                            }
                            
                            if (!isLast) currentInput = process.getInputStream();
                            
                            if (isLast && runInBackground) {
                                int newJobId = 1;
                                while (true) {
                                    boolean found = false;
                                    for (Job j : backgroundJobs) { if (j.id == newJobId) { found = true; break; } }
                                    if (!found) break;
                                    newJobId++;
                                }
                                Job job = new Job(newJobId, process, String.join(" ", tokens));
                                backgroundJobs.add(job);
                                System.out.println("[" + job.id + "] " + process.pid());
                            }
                        } catch (Exception e) {
                            System.out.println("Error: " + e.getMessage());
                            if (!isLast) currentInput = new java.io.ByteArrayInputStream(new byte[0]);
                        }
                    }
                }
                
                if (!runInBackground) {
                    for (Process p : externalProcesses) {
                        try { p.waitFor(); } catch(Exception e){}
                    }
                }
                continue;
            }

            String command = tokens.get(0);

            java.io.PrintStream originalOut = System.out;
            java.io.PrintStream fileOut = null;
            
            java.io.PrintStream originalErr = System.err;
            java.io.PrintStream fileErr = null;

            if (redirectOutput != null) {
                java.io.File f = new java.io.File(redirectOutput);
                if (!f.isAbsolute()) {
                    f = new java.io.File(System.getProperty("user.dir"), redirectOutput);
                }
                if (f.getParentFile() != null) f.getParentFile().mkdirs();
                fileOut = new java.io.PrintStream(new java.io.FileOutputStream(f, appendOutput));
                System.setOut(fileOut);
            }
            if (redirectError != null) {
                java.io.File f = new java.io.File(redirectError);
                if (!f.isAbsolute()) {
                    f = new java.io.File(System.getProperty("user.dir"), redirectError);
                }
                if (f.getParentFile() != null) f.getParentFile().mkdirs();
                fileErr = new java.io.PrintStream(new java.io.FileOutputStream(f, appendError));
                System.setErr(fileErr);
            }

            try {

            if (command.equals("exit")) {
                int exitCode = 0;
                if (tokens.size() > 1) {
                    try {
                        exitCode = Integer.parseInt(tokens.get(1));
                    } catch (NumberFormatException e) {
                        // fallback to 0
                    }
                }
                System.exit(exitCode);
            } else if (command.equals("echo")) {
                System.out.println(String.join(" ", tokens.subList(1, tokens.size())));
            } else if (command.equals("pwd")) {
                System.out.println(System.getProperty("user.dir"));
            } else if (command.equals("cd")) {
                if (tokens.size() > 1) {
                    String path = tokens.get(1);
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
                if (tokens.size() > 1) {
                    String target = tokens.get(1);
                    if (target.equals("echo") || target.equals("exit") || target.equals("type") || target.equals("pwd") || target.equals("cd") || target.equals("jobs")) {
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
            } else if (command.equals("jobs")) {
                for (int i = 0; i < backgroundJobs.size(); i++) {
                    Job job = backgroundJobs.get(i);
                    char sign = ' ';
                    if (i == backgroundJobs.size() - 1) {
                        sign = '+';
                    } else if (i == backgroundJobs.size() - 2) {
                        sign = '-';
                    }
                    if (job.process.isAlive()) {
                        System.out.println("[" + job.id + "]" + sign + "  Running                 " + job.command + " &");
                    } else {
                        System.out.println("[" + job.id + "]" + sign + "  Done                    " + job.command);
                    }
                }
                backgroundJobs.removeIf(j -> !j.process.isAlive());
            } else {
                String foundPath = getPath(command);
                if (foundPath != null) {
                    try {
                        ProcessBuilder pb = new ProcessBuilder(tokens);
                        pb.directory(new java.io.File(System.getProperty("user.dir")));
                        pb.inheritIO();
                        if (redirectOutput != null) {
                            java.io.File f = new java.io.File(redirectOutput);
                            if (!f.isAbsolute()) f = new java.io.File(System.getProperty("user.dir"), redirectOutput);
                            if (appendOutput) {
                                pb.redirectOutput(ProcessBuilder.Redirect.appendTo(f));
                            } else {
                                pb.redirectOutput(f);
                            }
                        }
                        if (redirectError != null) {
                            java.io.File f = new java.io.File(redirectError);
                            if (!f.isAbsolute()) f = new java.io.File(System.getProperty("user.dir"), redirectError);
                            if (appendError) {
                                pb.redirectError(ProcessBuilder.Redirect.appendTo(f));
                            } else {
                                pb.redirectError(f);
                            }
                        }
                        Process process = pb.start();
                        if (runInBackground) {
                            int newJobId = 1;
                            while (true) {
                                boolean found = false;
                                for (Job j : backgroundJobs) {
                                    if (j.id == newJobId) {
                                        found = true;
                                        break;
                                    }
                                }
                                if (!found) break;
                                newJobId++;
                            }
                            Job job = new Job(newJobId, process, String.join(" ", tokens));
                            backgroundJobs.add(job);
                            originalOut.println("[" + job.id + "] " + process.pid());
                        } else {
                            process.waitFor();
                        }
                    } catch (Exception e) {
                        originalOut.println("Error: " + e.getMessage());
                    }
                } else {
                    originalOut.println(input + ": command not found");
                }
            }
            } finally {
                if (fileOut != null) {
                    fileOut.close();
                    System.setOut(originalOut);
                }
                if (fileErr != null) {
                    fileErr.close();
                    System.setErr(originalErr);
                }
            }
        }
    }
}
