/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
import React from "react";
import { render, screen } from "@testing-library/react";
import '@testing-library/jest-dom';
import Spacer from "../../shared/Spacer";

describe('spacer tests', () => {

    test('test rendering the spacer component', () => {
        render(
            <Spacer />
        );

        const content = screen.getAllByTestId("spacer-test");
        const wrapper = content.pop();
        expect(wrapper).toBeDefined();
        if (typeof wrapper !== 'undefined') {
            const spacer = wrapper.querySelector('div');
            if (spacer !== null) {
                expect(spacer.style.borderBottom).toBe('3px solid black');
                expect(spacer.style.display).toBe('block');
                expect(spacer.style.margin).toBe('0px auto 10px');
                expect(spacer.style.width).toBe('65%');
            } else {
                fail('Spacer DIV object is undefined.');
            }
        } else {
            fail('Wrapper object is undefined.');
        }
    });
});