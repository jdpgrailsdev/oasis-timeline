# Oasis Timeline Web

[Typescript](https://www.typescriptlang.org/) based web application that hosts a visual timeline of events.

## Build and Deploy

### Build

```sh
> ./gradlew :oasis-timeline-web:clean :oasis-timeline-web:build
```

### Deploy

The published site must include Vite's generated `build/assets/` directory alongside
`index.html`; the HTML references the hashed JavaScript bundles in that directory.

```sh
> ./gradlew :oasis-timeline-web:clean :oasis-timeline-web:build :oasis-timeline-web:gitPublishPush
```

### Local Execution

```sh
> cd web
> npm ci
> npm run start
```

#### Docker

```sh
> cd web
> docker build -t oasis-timeline-web .
> docker run -p 8080:80 oasis-timeline-web
```

### Updating dependencies

```sh
> cd web
> npm outdated
> npm update
```

To update a specific dependency:

```sh
> cd web
> npm update "react"
```

To update a specific dependency to a specific/latest version:

```sh
> cd web
> npm install react@latest
```

### Testing

To execute the tests:
```sh
> cd web
> npm run test -- --watchAll=false
```

To view the coverage report:
```sh
> cd web
> npm run test -- --watchAll=false --coverage
```

