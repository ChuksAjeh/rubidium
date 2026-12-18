## Devlog - 2026-11-28/2026-12-08 - Scaffold and Setup

I actually started the project a couple of days ago. On the 
28th Nov but sitting with it properly now during this 
Christmas break (we all have our idea of fun let's not 
judge).

This project is very similar to another project I have; 
Caesium, the principles behind it are the same: dive 
deeper into a subject area without relying on AI for the 
coding portion. This may seem counter-intuitive, because 
most people are using AI coding to implement features 
quickly and on the fly. I can, and do this already with 
other projects, this is not that project. I want to learn 
and understand how low-latency applications work. And 
showcase a project that is the product of that learning.

That is not to say I will not use AI at all. I have an AI 
declaration showing the limits for which I will use AIs.
I will use AI for the following:
- Scaffolding: the Maven build (including the JMH and JCStress
  set-up in `bench`), the CI workflow, this README and the module
  READMEs, `data/README.md`, and the devlog and decision-record
  templates and stubs
- Drafting DESIGN.md from my own design plan
- Checking the project structure
- As a rubber duck, alongside the documentation

### Choices:
### Project structure and project builder:
I used maven to build my project. I have used Maven and 
Gradle but prefer to use maven. I use that with my of my 
work and personal projects.

Modules are defined around each task/function e.g. `bench` 
for benchmarking.

Architectural Decision Records (ADRs) is for design 
decisions. e.g. Why Type A vs Type B. As the project fills 
out/progresses I expect newer ADRs to exist and supersede 
the older ones.

Devlogs are simply to capture the day and what was done.
### Next Steps:

I plan to begin by doing some research into the FIX 
protocol and how it works. Then build some classes to model 
pricing.