#  Productivity Buddy

**Productivity Buddy** is a desktop application for monitoring active system processes and analyzing time usage across applications and categories.

The application helps users understand how they spend time on their computer by tracking running processes, measuring usage, and visualizing insights through charts.

---

##  Features

-  **Process Monitoring**
  - Real-time scanning of active system processes
  - Tracks CPU and memory usage

-  **Time Tracking**
  - Measures how long each process is active
  - Aggregates time per application and category

-  **Analytics & Visualization**
  - Pie chart by category
  - Bar chart by applications
  - Detailed process view

-  **Data Persistence**
  - Save and load application state (JSON)
  - Periodic CSV snapshots

-  **File Watching**
  - Automatically reacts to file changes using `WatchService`

-  **Concurrency**
  - `ScheduledExecutorService` for periodic tasks
  - `ForkJoinPool` for parallel processing
  - Producer-consumer pattern with `BlockingQueue`
  - Thread-safe structures (`ConcurrentHashMap`, `AtomicLong`, etc.)

---

##  Tech Stack

- **Language:** Java  
- **UI:** JavaFX  
- **System Monitoring:** OSHI  
- **Concurrency:** Java Concurrency API  
- **Persistence:** JSON (Gson), CSV  
- **Build Tool:** Maven  

---
