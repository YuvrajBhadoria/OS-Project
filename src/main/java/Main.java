import java.io.File;
import java.io.FileOutputStream;
import java.util.*;
import java.util.concurrent.TimeUnit;

public class Main {
    
    static class Job {
        int id;
        long pid;
        String cmd;
        Process process;
    }
    
    static List<Job> backgroundJobs = new ArrayList<>();

    public static void main(String[] args) throws Exception {
        Scanner sc = new Scanner(System.in);
        
        while (true) {
            List<Job> autoDoneJobs = new ArrayList<>();
            int autoBgSize = backgroundJobs.size();
            for (int j = 0; j < autoBgSize; j++) {
                Job job = backgroundJobs.get(j);
                char marker = ' ';
                if (j == autoBgSize - 1) marker = '+';
                else if (j == autoBgSize - 2) marker = '-';

                boolean alive = job.process.isAlive();
                if (alive) {
                    try { alive = !job.process.waitFor(150, TimeUnit.MILLISECONDS); } catch (Exception e) {}
                }

                if (!alive) {
                    System.out.println("[" + job.id + "]" + marker + "  Done                    " + job.cmd);
                    autoDoneJobs.add(job);
                }
            }
            backgroundJobs.removeAll(autoDoneJobs);

            System.out.print("$ ");

            String input = sc.nextLine();

            if (input.trim().isEmpty()) {
                continue;
            }

            List<String> wordsList = new ArrayList<>();
            StringBuilder currentWord = new StringBuilder();
            boolean inSingleQuote = false;
            boolean inDoubleQuote = false;
            boolean inWord = false;
            boolean escapeNext = false;

            for (int i = 0; i < input.length(); i++) {
                char c = input.charAt(i);

                if (escapeNext) {
                    currentWord.append(c);
                    inWord = true;
                    escapeNext = false;
                } else if (c == '\\') {
                    if (inSingleQuote) {
                        currentWord.append(c);
                        inWord = true;
                    } else if (inDoubleQuote) {
                        if (i + 1 < input.length()) {
                            char next = input.charAt(i + 1);
                            if (next == '\\' || next == '"' || next == '$' || next == '`' || next == '\n') {
                                currentWord.append(next);
                                i++;
                            } else {
                                currentWord.append(c);
                            }
                        } else {
                            currentWord.append(c);
                        }
                        inWord = true;
                    } else {
                        escapeNext = true;
                        inWord = true;
                    }
                } else if (c == '\'' && !inDoubleQuote) {
                    inSingleQuote = !inSingleQuote;
                    inWord = true;
                } else if (c == '"' && !inSingleQuote) {
                    inDoubleQuote = !inDoubleQuote;
                    inWord = true;
                } else if (Character.isWhitespace(c) && !inSingleQuote && !inDoubleQuote) {
                    if (inWord) {
                        wordsList.add(currentWord.toString());
                        currentWord.setLength(0);
                        inWord = false;
                    }
                } else if (c == '|' && !inSingleQuote && !inDoubleQuote) {
                    if (inWord) {
                        wordsList.add(currentWord.toString());
                        currentWord.setLength(0);
                        inWord = false;
                    }
                    wordsList.add("|");
                } else {
                    currentWord.append(c);
                    inWord = true;
                }
            }
            if (inWord) {
                wordsList.add(currentWord.toString());
            }

            if (wordsList.isEmpty()) {
                continue;
            }

            String[] rawWords = wordsList.toArray(new String[0]);
            
            boolean hasPipe = false;
            List<String[]> pipelineCmds = new ArrayList<>();
            List<String> currentCmd = new ArrayList<>();
            
            for (String word : rawWords) {
                if (word.equals("|")) {
                    hasPipe = true;
                    if (!currentCmd.isEmpty()) {
                        pipelineCmds.add(currentCmd.toArray(new String[0]));
                        currentCmd.clear();
                    }
                } else {
                    currentCmd.add(word);
                }
            }
            if (!currentCmd.isEmpty()) {
                pipelineCmds.add(currentCmd.toArray(new String[0]));
            }
            
            if (hasPipe && pipelineCmds.size() >= 2) {
                executePipeline(pipelineCmds);
                continue;
            }

            boolean runInBackground = false;
            if (rawWords.length > 0 && rawWords[rawWords.length - 1].equals("&")) {
                runInBackground = true;
                String[] newRawWords = new String[rawWords.length - 1];
                System.arraycopy(rawWords, 0, newRawWords, 0, rawWords.length - 1);
                rawWords = newRawWords;
            }
            
            String jobCmdStr = String.join(" ", rawWords);

            String outFile = null;
            boolean appendOut = false;
            String errFile = null;
            boolean appendErr = false;
            List<String> cleanWords = new ArrayList<>();
            
            for (int i = 0; i < rawWords.length; i++) {
                if ((rawWords[i].equals(">") || rawWords[i].equals("1>")) && i + 1 < rawWords.length) {
                    outFile = rawWords[i + 1];
                    appendOut = false;
                    i++; 
                } else if ((rawWords[i].equals(">>") || rawWords[i].equals("1>>")) && i + 1 < rawWords.length) {
                    outFile = rawWords[i + 1];
                    appendOut = true;
                    i++;
                } else if (rawWords[i].equals("2>") && i + 1 < rawWords.length) {
                    errFile = rawWords[i + 1];
                    appendErr = false;
                    i++;
                } else if (rawWords[i].equals("2>>") && i + 1 < rawWords.length) {
                    errFile = rawWords[i + 1];
                    appendErr = true;
                    i++;
                } else {
                    cleanWords.add(rawWords[i]);
                }
            }
            
            String[] words = cleanWords.toArray(new String[0]);
            if (words.length == 0) continue;

            String cmd = words[0];
            String[] rest = Arrays.copyOfRange(words, 1, words.length);
            String cmdArgs = String.join(" ", rest);
            
            if (Objects.equals(cmd, "exit")) {
                break;
            } 
            else if (Objects.equals(cmd, "echo")) {
                if (errFile != null) {
                    try { new FileOutputStream(errFile, appendErr).close(); } catch (Exception e) {}
                }
                if (outFile != null) {
                    try (FileOutputStream fos = new FileOutputStream(outFile, appendOut)) {
                        fos.write((cmdArgs + "\n").getBytes());
                    } catch (Exception e) {
                        System.out.println("Error writing to file: " + e.getMessage());
                    }
                } else {
                    System.out.println(cmdArgs);
                }
            }
            else if (Objects.equals(cmd, "type")) {
                if (errFile != null) {
                    try { new FileOutputStream(errFile, appendErr).close(); } catch (Exception e) {}
                }
                String typeOut = type(cmdArgs);
                if (outFile != null) {
                    try (FileOutputStream fos = new FileOutputStream(outFile, appendOut)) {
                        fos.write((typeOut + "\n").getBytes());
                    } catch (Exception e) {
                        System.out.println("Error writing to file: " + e.getMessage());
                    }
                } else {
                    System.out.println(typeOut);
                }
            }
            else if (Objects.equals(cmd, "pwd")) {
                if (errFile != null) {
                    try { new FileOutputStream(errFile, appendErr).close(); } catch (Exception e) {}
                }
                String pwdOut = System.getProperty("user.dir");
                if (outFile != null) {
                    try (FileOutputStream fos = new FileOutputStream(outFile, appendOut)) {
                        fos.write((pwdOut + "\n").getBytes());
                    } catch (Exception e) {
                        System.out.println("Error writing to file: " + e.getMessage());
                    }
                } else {
                    System.out.println(pwdOut);
                }
            }
            else if (Objects.equals(cmd, "cd")) {
                if (errFile != null) {
                    try { new FileOutputStream(errFile, appendErr).close(); } catch (Exception e) {}
                }
                if (outFile != null) {
                    try { new FileOutputStream(outFile, appendOut).close(); } catch (Exception e) {}
                }
                changeDirectory(cmdArgs);
            }
            else if (Objects.equals(cmd, "jobs")) {
                if (errFile != null) {
                    try { new FileOutputStream(errFile, appendErr).close(); } catch (Exception e) {}
                }
                
                String jobsOut = getJobsOutput();
                
                if (jobsOut.length() > 0) {
                    if (outFile != null) {
                        try (FileOutputStream fos = new FileOutputStream(outFile, appendOut)) {
                            fos.write(jobsOut.getBytes());
                        } catch (Exception e) {
                            System.out.println("Error writing to file: " + e.getMessage());
                        }
                    } else {
                        System.out.print(jobsOut);
                    }
                } else if (outFile != null) {
                    try { new FileOutputStream(outFile, appendOut).close(); } catch (Exception e) {}
                }
            }
            else {
                String execPath = getExecutable(cmd);
                if (execPath != null) {
                    executeExternal(words, outFile, appendOut, errFile, appendErr, runInBackground, jobCmdStr);
                } else {
                    System.out.println(cmd + ": command not found");
                }
            }
        }

        sc.close();
    }

    private static final HashSet<String> inbuilt_cmd = new HashSet<>(Arrays.asList("echo","exit","type","pwd","cd","jobs"));

    private static String type(String cmd) {
        if (inbuilt_cmd.contains(cmd)) {
            return (cmd + " is a shell builtin");
        }

        String paths = System.getenv("PATH");
        if (paths == null) return (cmd + ": not found");
        String[] pathdirs = paths.split(":");

        for (String path : pathdirs) {   
            File file = new File(path,cmd);
            if (file.exists() && file.canExecute()) {
                return (cmd + " is " + file.getAbsolutePath());
            }
        }
        
        return (cmd + ": not found");
    }

    private static String getExecutable(String cmd) {
        File directFile = new File(cmd);
        if (directFile.exists() && directFile.canExecute()) {
            return directFile.getAbsolutePath();
        }

        String paths = System.getenv("PATH");
        if (paths == null) return null;
        String[] pathdirs = paths.split(":");

        for (String path : pathdirs) {
            File file = new File(path, cmd);
            if (file.exists() && file.canExecute()) {
                return file.getAbsolutePath();
            }
        }

        return null;
    }

    private static String getJobsOutput() {
        StringBuilder jobsOut = new StringBuilder();
        List<Job> doneJobs = new ArrayList<>();
        int bgSize = backgroundJobs.size();
        
        for (int j = 0; j < bgSize; j++) {
            Job job = backgroundJobs.get(j);
            char marker = ' ';
            if (j == bgSize - 1) marker = '+';
            else if (j == bgSize - 2) marker = '-';
            
            boolean alive = job.process.isAlive();
            if (alive) {
                try { alive = !job.process.waitFor(150, TimeUnit.MILLISECONDS); } catch (Exception e) {}
            }

            if (alive) {
                jobsOut.append("[").append(job.id).append("]").append(marker).append("  Running                 ").append(job.cmd).append(" &\n");
            } else {
                jobsOut.append("[").append(job.id).append("]").append(marker).append("  Done                    ").append(job.cmd).append("\n");
                doneJobs.add(job);
            }
        }
        
        backgroundJobs.removeAll(doneJobs);
        return jobsOut.toString();
    }

    private static String getBuiltinOutput(String[] words) {
        String cmd = words[0];
        String cmdArgs = "";
        if (words.length > 1) {
            cmdArgs = String.join(" ", Arrays.copyOfRange(words, 1, words.length));
        }

        if (cmd.equals("echo")) {
            return cmdArgs + "\n";
        } else if (cmd.equals("type")) {
            return type(cmdArgs) + "\n";
        } else if (cmd.equals("pwd")) {
            return System.getProperty("user.dir") + "\n";
        } else if (cmd.equals("cd")) {
            changeDirectory(cmdArgs);
            return "";
        } else if (cmd.equals("jobs")) {
            return getJobsOutput();
        } else if (cmd.equals("exit")) {
            System.exit(0);
        }
        return "";
    }

    private static void executePipeline(List<String[]> cmds) {
        if (cmds.isEmpty() || cmds.size() == 1) return;

        boolean firstIsBuiltin = inbuilt_cmd.contains(cmds.get(0)[0]);
        boolean lastIsBuiltin = inbuilt_cmd.contains(cmds.get(cmds.size() - 1)[0]);

        for (int i = 0; i < cmds.size(); i++) {
            if (inbuilt_cmd.contains(cmds.get(i)[0])) {
                if (i > 0 && i < cmds.size() - 1) {
                    System.out.println(cmds.get(i)[0] + ": command not found");
                    return;
                }
                continue;
            }
            String execPath = getExecutable(cmds.get(i)[0]);
            if (execPath == null) {
                System.out.println(cmds.get(i)[0] + ": command not found");
                return;
            }
            cmds.get(i)[0] = execPath;
        }

        List<ProcessBuilder> pbs = new ArrayList<>();
        int startIdx = firstIsBuiltin ? 1 : 0;
        int endIdx = lastIsBuiltin ? cmds.size() - 1 : cmds.size();

        for (int i = startIdx; i < endIdx; i++) {
            pbs.add(new ProcessBuilder(cmds.get(i)));
        }

        try {
            if (pbs.isEmpty()) {
                if (firstIsBuiltin) getBuiltinOutput(cmds.get(0));
                if (lastIsBuiltin) System.out.print(getBuiltinOutput(cmds.get(cmds.size() - 1)));
                return;
            }

            if (!firstIsBuiltin) {
                pbs.get(0).redirectInput(ProcessBuilder.Redirect.INHERIT);
            } else {
                pbs.get(0).redirectInput(ProcessBuilder.Redirect.PIPE);
            }

            if (!lastIsBuiltin) {
                pbs.get(pbs.size() - 1).redirectOutput(ProcessBuilder.Redirect.INHERIT);
            } else {
                if (System.getProperty("os.name").toLowerCase().contains("win")) {
                    pbs.get(pbs.size() - 1).redirectOutput(new File("NUL"));
                } else {
                    pbs.get(pbs.size() - 1).redirectOutput(new File("/dev/null"));
                }
            }

            for (ProcessBuilder pb : pbs) {
                pb.redirectError(ProcessBuilder.Redirect.INHERIT);
            }

            List<Process> processes = ProcessBuilder.startPipeline(pbs);

            if (firstIsBuiltin) {
                String out1 = getBuiltinOutput(cmds.get(0));
                java.io.OutputStream os = processes.get(0).getOutputStream();
                os.write(out1.getBytes());
                os.flush();
                os.close();
            }

            if (lastIsBuiltin) {
                System.out.print(getBuiltinOutput(cmds.get(cmds.size() - 1)));
            }

            for (Process p : processes) {
                p.waitFor();
            }
        } catch (Exception e) {
            System.out.println("Error executing pipeline.");
        }
    }

    private static void executeExternal(String[] commandWithArgs, String outFile, boolean appendOut, String errFile, boolean appendErr, boolean runInBackground, String jobCmdStr) {
        try {
            ProcessBuilder pb = new ProcessBuilder(commandWithArgs);
            
            pb.redirectInput(ProcessBuilder.Redirect.INHERIT);
            
            if (outFile != null) {
                File output = new File(outFile);
                if (appendOut) {
                    pb.redirectOutput(ProcessBuilder.Redirect.appendTo(output));
                } else {
                    pb.redirectOutput(output);
                }
            } else {
                pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
            }
            
            if (errFile != null) {
                File error = new File(errFile);
                if (appendErr) {
                    pb.redirectError(ProcessBuilder.Redirect.appendTo(error));
                } else {
                    pb.redirectError(error);
                }
            } else {
                pb.redirectError(ProcessBuilder.Redirect.INHERIT);
            }
            
            Process process = pb.start();
            if (runInBackground) {
                long pid = process.pid();
                Job job = new Job();
                int nextId = 1;
                if (!backgroundJobs.isEmpty()) {
                    nextId = backgroundJobs.get(backgroundJobs.size() - 1).id + 1;
                }
                job.id = nextId;
                job.pid = pid;
                job.cmd = jobCmdStr;
                job.process = process;
                backgroundJobs.add(job);
                System.out.println("[" + job.id + "] " + pid);
            } else {
                process.waitFor();
            }
        } catch (Exception e) {
            System.out.println("Error executing command.");
        }
    }

    private static void changeDirectory(String targetPath) {
        if (Objects.equals(targetPath, "~")) {
            targetPath = System.getenv("HOME");
            if (targetPath == null) {
                targetPath = System.getProperty("user.home");
            }
        }

        File file = new File(targetPath);

        if (!file.isAbsolute()) {
            file = new File(System.getProperty("user.dir"), targetPath);
        }

        try {
            file = file.getCanonicalFile();

            if (file.exists() && file.isDirectory()) {
                System.setProperty("user.dir", file.getAbsolutePath());
            } else {
                System.out.println("cd: " + targetPath + ": No such file or directory");
            }
        } catch (Exception e) {
            System.out.println("cd: " + targetPath + ": No such file or directory");
        }
    }
}