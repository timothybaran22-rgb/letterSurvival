LETTER SURVIVAL — Fabric 1.21.11
Source project; not a compiled mod. Requires Java 21 and Gradle 9.2.1.
Open this folder in IntelliJ IDEA as a Gradle project, or run gradle build
with Gradle 9.2.1 installed. Internet access is needed for dependencies.
Copy the non-sources JAR in build/libs into the host/server mods folder
along with Fabric API for 1.21.11. For LAN, the host installs both.
Use a new world or backup: chunk deletion is permanent.
Commands: /letters start, /letters stop, /letters skip, /letters time 60.
All players can control the challenge (private co-op design).
Survival/adventure players participate; creative and spectators do not.
Shared letter is selected from solid blocks present in all current chunks
at roll time, using English registry IDs. If no common letter exists, retry
in five seconds. Two-second roll followed by the full round timer.
A failed chunk is erased in batches; both players are affected if sharing it.
Deletion finishes even after stop. Do not shut down during deletion.
Fluids or blocks from neighboring chunks may later flow/fall into the void.
Not compiled or play-tested in the creation environment.
