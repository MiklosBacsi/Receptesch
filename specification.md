# Homework specification - Receptesch

## Overview

The task is to create a recipe book full-stack web application. It uses Hungarian language on the site, but English in the code.

## Features

### The construction, modification and removal of recipes

Recipes can be created with attributes, and they can later be modified or even deleted.

### Search and filter

We can search recipes by name and filter them by the attributes.

### Ingredient portion calculator

There should be portion calculator (hozzávaló adag kalkulátor), with which we can set the target people (who will consume the food/drink), and it automatically calculates the amount for every ingredient.

### Toplist, most recent, random

There should be `toplist` (toplista), a `most recents` (legfrissebbek) and a `random` page as well.

### Flowchart

For each recipe we can optionally define a flowchart, which illustrates how every step is related.

To implement this we can create DAG: for the Nth step we can tick whether it is dependent on step1, step2, ..., stepN-1.

### Staring recipes

A (loged-in) user can star recipes. The top-rated ones would be at the beginning of the toplist. The count of stars are shown for a recipe. Users can search back recepies they have previously starred.

## Users

This application should support multiple users.

The login will be handled with a simple username and password login for now (because the project will use an OIDC service in the future).

There should be admins, who have privileged rights. The roles are the following: {ADMIN, USER, GUEST}. We can choose a user's role when registering (USER or ADMIN).

## Used technologies

- Backend: Spring Boot, Kotlin, Gradle, Swagger
- Frontend: React, TypeScript, Vite, Mermaid
